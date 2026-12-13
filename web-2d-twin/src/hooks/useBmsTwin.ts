import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  DEMO_USERS,
  acknowledgeAlarm,
  buildWsUrl,
  downloadAuditReport,
  fetchAuditLogs,
  fetchFloorSnapshot,
  fetchFloors,
  fetchPointTrends,
  fetchPoints,
  fetchSnapshot,
  loginDemoUser,
  sendPriorityOverride,
  sendRelinquish,
} from "../api/bmsClient";
import type {
  AuditLogDto,
  BuildingSnapshotDto,
  DemoUserOption,
  FloorSnapshotDto,
  FloorSummaryDto,
  PointDetailDto,
  TelemetryFrameDto,
  TrendSampleDto,
} from "../types/bms";

export type ConnectionHealth = "CONNECTING" | "LIVE" | "STALE" | "OFFLINE";

export const TREND_POINT_OPTIONS = [
  { id: "CORE_OT.temp", label: "Core OT Temp" },
  { id: "NORTH_ICU.temp", label: "North ICU Temp" },
  { id: "SOUTH_NICU.temp", label: "South NICU Temp" },
  { id: "EAST_BMT.temp", label: "East BMT Temp" },
  { id: "WEST_OPD.temp", label: "West OPD Temp" },
  { id: "AHU01_SAT_SP", label: "AHU SAT Setpoint" },
  { id: "ahu01.sup_air_temp", label: "AHU Supply Air Temp" },
  { id: "ch01.chws_temp", label: "Chiller CHWS Temp" },
  { id: "ch01.chwr_temp", label: "Chiller CHWR Temp" },
] as const;

const RECONNECT_DELAYS_MS = [1000, 2000, 5000, 15000];

export function useBmsTwin() {
  const [backendUrl, setBackendUrl] = useState<string>(() => {
    const saved = localStorage.getItem("aether_twin_backend_url");
    return saved !== null ? saved : "";
  });
  const [selectedUser, setSelectedUser] = useState<DemoUserOption>(() => {
    const savedEmail = sessionStorage.getItem("aether_twin_auth_email");
    return DEMO_USERS.find((u) => u.email === savedEmail) ?? DEMO_USERS[0];
  });
  const [token, setToken] = useState<string | null>(() =>
    sessionStorage.getItem("aether_twin_auth_token")
  );
  const [isAuthenticated, setIsAuthenticated] = useState<boolean>(
    () => Boolean(sessionStorage.getItem("aether_twin_auth_token"))
  );
  const [authError, setAuthError] = useState<string | null>(null);

  const [snapshot, setSnapshot] = useState<BuildingSnapshotDto | null>(null);
  const [floors, setFloors] = useState<FloorSummaryDto[]>([]);
  const [selectedFloorCode, setSelectedFloorCode] = useState<string>("1F");
  const [floorSnapshot, setFloorSnapshot] = useState<FloorSnapshotDto | null>(null);
  const [points, setPoints] = useState<PointDetailDto[]>([]);
  const [auditLogs, setAuditLogs] = useState<AuditLogDto[]>([]);
  const [selectedTrendPointId, setSelectedTrendPointId] = useState<string>("CORE_OT.temp");
  const [trendSamples, setTrendSamples] = useState<TrendSampleDto[]>([]);
  const [trendUnit, setTrendUnit] = useState<string>("°C");

  const [wsConnected, setWsConnected] = useState<boolean>(false);
  const [lastUpdateMs, setLastUpdateMs] = useState<number | null>(null);
  const [lastEventType, setLastEventType] = useState<string>("init");

  const tokenRef = useRef<string | null>(null);
  tokenRef.current = token;
  const backendUrlRef = useRef<string>(backendUrl);
  backendUrlRef.current = backendUrl;
  const selectedFloorRef = useRef<string>(selectedFloorCode);
  selectedFloorRef.current = selectedFloorCode;
  const selectedTrendRef = useRef<string>(selectedTrendPointId);
  selectedTrendRef.current = selectedTrendPointId;

  const updateBackendUrl = useCallback((nextUrl: string) => {
    const cleaned = nextUrl.trim();
    localStorage.setItem("aether_twin_backend_url", cleaned);
    setBackendUrl(cleaned);
  }, []);

  const signInWithCredentials = useCallback(
    async (email: string, password: string, matchedPreset?: DemoUserOption) => {
      setAuthError(null);
      const res = await loginDemoUser(backendUrl, email, password);
      const matchedRole = (
        ["mechanic", "engineer", "facility_admin", "super_admin"].includes(res.role)
          ? res.role
          : "engineer"
      ) as DemoUserOption["role"];
      const nextUser: DemoUserOption =
        matchedPreset ??
        DEMO_USERS.find((u) => u.email.toLowerCase() === res.email.toLowerCase()) ?? {
          label: res.full_name,
          role: matchedRole,
          email: res.email,
          canControl: res.role !== "mechanic",
        };
      sessionStorage.setItem("aether_twin_auth_token", res.access_token);
      sessionStorage.setItem("aether_twin_auth_email", nextUser.email);
      setSelectedUser(nextUser);
      setToken(res.access_token);
      setIsAuthenticated(true);
    },
    [backendUrl]
  );

  const switchAuthenticatedRole = useCallback(
    (nextUser: DemoUserOption) => {
      setSelectedUser(nextUser);
      sessionStorage.setItem("aether_twin_auth_email", nextUser.email);
      if (!isAuthenticated) return;
      loginDemoUser(backendUrl, nextUser.email)
        .then((res) => {
          sessionStorage.setItem("aether_twin_auth_token", res.access_token);
          setToken(res.access_token);
          setAuthError(null);
        })
        .catch((err: unknown) => {
          setAuthError(err instanceof Error ? err.message : "Role switch failed");
        });
    },
    [backendUrl, isAuthenticated]
  );

  const signOut = useCallback(() => {
    sessionStorage.removeItem("aether_twin_auth_token");
    sessionStorage.removeItem("aether_twin_auth_email");
    setIsAuthenticated(false);
    setToken(null);
    setSnapshot(null);
    setFloorSnapshot(null);
    setAuditLogs([]);
    setPoints([]);
    setWsConnected(false);
  }, []);

  const exportAuditReport = useCallback(
    async (format: "csv" | "xlsx") => {
      if (!token) throw new Error("Not authenticated");
      await downloadAuditReport(backendUrl, token, format);
    },
    [backendUrl, token]
  );

  const refreshAuxiliaryData = useCallback(async () => {
    const activeToken = tokenRef.current;
    if (!activeToken) return;
    const base = backendUrlRef.current;
    const activeFloor = selectedFloorRef.current;
    try {
      const [pts, audits, trends, flList, flSnap] = await Promise.all([
        fetchPoints(base, activeToken),
        fetchAuditLogs(base, activeToken, 40),
        fetchPointTrends(base, activeToken, selectedTrendRef.current, "24h"),
        fetchFloors(base, activeToken),
        fetchFloorSnapshot(base, activeToken, activeFloor),
      ]);
      setPoints(pts);
      setAuditLogs(audits);
      setTrendSamples(trends.samples);
      setTrendUnit(trends.unit || "°C");
      setFloors(flList);
      setFloorSnapshot(flSnap);
    } catch {
      // Auxiliary refresh failures don't clear retained snapshot
    }
  }, []);

  // Immediately load floor snapshot + update default trend point when switching floor
  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    fetchFloorSnapshot(backendUrl, token, selectedFloorCode)
      .then((flSnap) => {
        if (cancelled) return;
        setFloorSnapshot(flSnap);
        if (flSnap.zones.length > 0 && !selectedTrendRef.current.startsWith(flSnap.zones[0].id)) {
          setSelectedTrendPointId(`${flSnap.zones[0].id}.temp`);
        } else if (selectedFloorCode === "PLANT") {
          setSelectedTrendPointId("ch01.chws_temp");
        }
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [backendUrl, token, selectedFloorCode]);

  // Refresh trends immediately when user switches selected trend point
  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    fetchPointTrends(backendUrl, token, selectedTrendPointId, "24h")
      .then((res) => {
        if (cancelled) return;
        setTrendSamples(res.samples);
        setTrendUnit(res.unit || "°C");
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [backendUrl, token, selectedTrendPointId]);

  // WebSocket subscription with exponential backoff (1s, 2s, 5s, 15s) + initial HTTP hydration
  useEffect(() => {
    if (!token) return;
    let disposed = false;
    let socket: WebSocket | null = null;
    let reconnectTimer: number | null = null;
    let heartbeatTimer: number | null = null;
    let attempt = 0;

    // Initial HTTP hydration
    Promise.all([
      fetchSnapshot(backendUrl, token),
      fetchPoints(backendUrl, token),
      fetchAuditLogs(backendUrl, token, 40),
      fetchPointTrends(backendUrl, token, selectedTrendRef.current, "24h"),
    ])
      .then(([snap, pts, audits, trends]) => {
        if (disposed) return;
        setSnapshot(snap);
        setPoints(pts);
        setAuditLogs(audits);
        setTrendSamples(trends.samples);
        setTrendUnit(trends.unit || "°C");
        setLastUpdateMs(Date.now());
      })
      .catch((err: unknown) => {
        if (disposed) return;
        setAuthError(err instanceof Error ? err.message : "Failed to load snapshot");
      });

    const connectWs = () => {
      if (disposed) return;
      const wsUrl = buildWsUrl(backendUrl, token);
      socket = new WebSocket(wsUrl);

      socket.onopen = () => {
        if (disposed) return;
        attempt = 0;
        setWsConnected(true);
        setAuthError(null);
        heartbeatTimer = window.setInterval(() => {
          if (socket?.readyState === WebSocket.OPEN) {
            socket.send("ping");
          }
        }, 12000);
      };

      socket.onmessage = (event) => {
        if (disposed || event.data === "pong") return;
        try {
          const frame = JSON.parse(String(event.data)) as TelemetryFrameDto;
          if (frame.snapshot) {
            setSnapshot(frame.snapshot);
            setLastUpdateMs(Date.now());
            setLastEventType(frame.event_type || "telemetry_update");
            void refreshAuxiliaryData();
          }
        } catch {
          // ignore malformed frames
        }
      };

      socket.onerror = () => {
        if (disposed) return;
        setWsConnected(false);
      };

      socket.onclose = () => {
        if (disposed) return;
        setWsConnected(false);
        if (heartbeatTimer !== null) {
          window.clearInterval(heartbeatTimer);
          heartbeatTimer = null;
        }
        const delayMs = RECONNECT_DELAYS_MS[Math.min(attempt, RECONNECT_DELAYS_MS.length - 1)];
        attempt += 1;
        reconnectTimer = window.setTimeout(connectWs, delayMs);
      };
    };

    connectWs();

    return () => {
      disposed = true;
      setWsConnected(false);
      if (reconnectTimer !== null) window.clearTimeout(reconnectTimer);
      if (heartbeatTimer !== null) window.clearInterval(heartbeatTimer);
      if (socket) {
        try {
          socket.close();
        } catch {
          // ignore close errors
        }
      }
    };
  }, [backendUrl, token, refreshAuxiliaryData]);

  const connectionHealth: ConnectionHealth = useMemo(() => {
    if (!token && authError) return "OFFLINE";
    if (!wsConnected) return snapshot ? "OFFLINE" : "CONNECTING";
    if (snapshot?.device_status === "STALE") return "STALE";
    return "LIVE";
  }, [token, authError, wsConnected, snapshot]);

  const issueOverride = useCallback(
    async (pointId: string, assetId: string, targetValue: number, autoRelinquishMinutes: number) => {
      if (!token) throw new Error("Not authenticated");
      const res = await sendPriorityOverride(backendUrl, token, {
        pointId,
        assetId,
        priorityLevel: 8,
        targetValue,
        autoRelinquishMinutes,
        operatorRole: selectedUser.role,
      });
      const freshSnap = await fetchSnapshot(backendUrl, token);
      setSnapshot(freshSnap);
      setLastUpdateMs(Date.now());
      await refreshAuxiliaryData();
      return res;
    },
    [backendUrl, token, selectedUser.role, refreshAuxiliaryData]
  );

  const issueRelinquish = useCallback(
    async (pointId: string, assetId: string) => {
      if (!token) throw new Error("Not authenticated");
      const res = await sendRelinquish(backendUrl, token, {
        pointId,
        assetId,
        priorityLevel: 8,
        operatorRole: selectedUser.role,
      });
      const freshSnap = await fetchSnapshot(backendUrl, token);
      setSnapshot(freshSnap);
      setLastUpdateMs(Date.now());
      await refreshAuxiliaryData();
      return res;
    },
    [backendUrl, token, selectedUser.role, refreshAuxiliaryData]
  );

  const ackAlarm = useCallback(
    async (alarmId: string, note?: string) => {
      if (!token) throw new Error("Not authenticated");
      const res = await acknowledgeAlarm(backendUrl, token, alarmId, selectedUser.role, note);
      const freshSnap = await fetchSnapshot(backendUrl, token);
      setSnapshot(freshSnap);
      setLastUpdateMs(Date.now());
      await refreshAuxiliaryData();
      return res;
    },
    [backendUrl, token, selectedUser.role, refreshAuxiliaryData]
  );

  const forceRefresh = useCallback(async () => {
    if (!token) return;
    const freshSnap = await fetchSnapshot(backendUrl, token);
    setSnapshot(freshSnap);
    setLastUpdateMs(Date.now());
    await refreshAuxiliaryData();
  }, [backendUrl, token, refreshAuxiliaryData]);

  return {
    backendUrl,
    updateBackendUrl,
    isAuthenticated,
    signInWithCredentials,
    signOut,
    selectedUser,
    setSelectedUser: switchAuthenticatedRole,
    authError,
    snapshot,
    floors,
    selectedFloorCode,
    setSelectedFloorCode,
    floorSnapshot,
    points,
    auditLogs,
    selectedTrendPointId,
    setSelectedTrendPointId,
    trendSamples,
    trendUnit,
    connectionHealth,
    lastUpdateMs,
    lastEventType,
    issueOverride,
    issueRelinquish,
    ackAlarm,
    exportAuditReport,
    forceRefresh,
  };
}
