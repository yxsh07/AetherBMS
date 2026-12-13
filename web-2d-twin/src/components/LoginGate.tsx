import React, { useState } from "react";
import { Activity, Lock, Server, ShieldCheck } from "lucide-react";
import { DEMO_USERS } from "../api/bmsClient";
import type { DemoUserOption } from "../types/bms";

interface LoginGateProps {
  backendUrl: string;
  onUpdateBackendUrl: (nextUrl: string) => void;
  onSignIn: (email: string, password: string, matchedUser?: DemoUserOption) => Promise<void>;
}

const ROLE_SCOPE: Record<string, string> = {
  engineer: "Safe P8 overrides · P1–P6 interlocks locked",
  facility_admin: "Full plant governance · Audit control",
  super_admin: "Multi-site supervisor · All privileges",
  mechanic: "Read-only equipment · Field WOs & PM logs",
};

export const LoginGate: React.FC<LoginGateProps> = ({
  backendUrl,
  onUpdateBackendUrl,
  onSignIn,
}) => {
  const [selectedPreset, setSelectedPreset] = useState<DemoUserOption>(DEMO_USERS[0]);
  const [email, setEmail] = useState<string>(DEMO_USERS[0].email);
  const [password, setPassword] = useState<string>("demo-pass");
  const [showServerConfig, setShowServerConfig] = useState<boolean>(false);
  const [serverDraft, setServerDraft] = useState<string>(backendUrl);
  const [busy, setBusy] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);

  const handleSelectRole = (user: DemoUserOption) => {
    setSelectedPreset(user);
    setEmail(user.email);
    setPassword("demo-pass");
    setError(null);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      if (showServerConfig && serverDraft.trim() !== backendUrl.trim()) {
        onUpdateBackendUrl(serverDraft);
      }
      const matched = DEMO_USERS.find((u) => u.email.toLowerCase() === email.trim().toLowerCase());
      await onSignIn(email.trim(), password, matched ?? selectedPreset);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Authentication failed");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-[#F4F5F6] px-4 py-8">
      <div className="w-full max-w-[440px] rounded-2xl border border-[#E2E4E9] bg-white p-6 shadow-card">
        <div className="mb-5 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#111316] text-white">
              <Activity className="h-5 w-5" strokeWidth={1.75} />
            </div>
            <div>
              <h1 className="text-lg font-semibold text-[#111316]">Sign in to AetherBMS</h1>
              <p className="text-xs text-[#5B616E]">Virtual Multispecialty Hospital · RBAC Portal</p>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setShowServerConfig((v) => !v)}
            title="Configure backend server URL"
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1.5 text-xs font-medium text-[#374151] hover:bg-[#EAECEF]"
          >
            <Server className="h-3.5 w-3.5 text-[#5B616E]" strokeWidth={1.75} />
            Server
          </button>
        </div>

        {/* RBAC Quick Role Presets */}
        <div className="mb-4">
          <div className="mb-2 flex items-center justify-between">
            <span className="text-xs font-medium text-[#5B616E]">Operator role profile</span>
            <span className="inline-flex items-center gap-1 text-[11px] font-medium text-[#2563EB]">
              <ShieldCheck className="h-3.5 w-3.5" strokeWidth={1.75} />
              BACnet RBAC
            </span>
          </div>
          <div className="grid grid-cols-2 gap-2">
            {DEMO_USERS.map((u) => {
              const active = selectedPreset.email === u.email && email.toLowerCase() === u.email;
              return (
                <button
                  key={u.role}
                  type="button"
                  onClick={() => handleSelectRole(u)}
                  className={`rounded-xl border px-3 py-2 text-left ease-unslop ${
                    active
                      ? "border-[#2563EB] bg-[#EFF6FF]"
                      : "border-[#E2E4E9] bg-[#FAFBFD] hover:bg-[#F4F5F6]"
                  }`}
                >
                  <div className="text-xs font-semibold text-[#111316]">{u.label}</div>
                  <div className="mt-0.5 line-clamp-1 text-[10.5px] text-[#5B616E]">
                    {ROLE_SCOPE[u.role] ?? u.role}
                  </div>
                </button>
              );
            })}
          </div>
        </div>

        <form onSubmit={handleSubmit} className="space-y-3.5">
          {showServerConfig && (
            <div>
              <label className="mb-1 block text-xs font-medium text-[#5B616E]">
                FastAPI server URL (blank = Vite proxy)
              </label>
              <input
                type="text"
                value={serverDraft}
                onChange={(e) => setServerDraft(e.target.value)}
                placeholder="http://localhost:8080"
                className="w-full rounded-lg border border-[#D1D5DB] bg-white px-3 py-2 font-mono text-xs text-[#111316] outline-none focus:border-[#2563EB]"
              />
            </div>
          )}

          <div>
            <label className="mb-1 block text-xs font-medium text-[#5B616E]">
              Operator email
            </label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="w-full rounded-lg border border-[#D1D5DB] bg-white px-3 py-2 text-sm text-[#111316] outline-none focus:border-[#2563EB]"
            />
          </div>

          <div>
            <label className="mb-1 block text-xs font-medium text-[#5B616E]">
              Password
            </label>
            <input
              type="password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              className="w-full rounded-lg border border-[#D1D5DB] bg-white px-3 py-2 font-mono text-sm text-[#111316] outline-none focus:border-[#2563EB]"
            />
          </div>

          {error && (
            <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs font-medium text-[#DC2626]">
              {error}
            </div>
          )}

          <button
            type="submit"
            disabled={busy}
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#111316] px-4 py-2.5 text-sm font-semibold text-white hover:bg-[#1F242B] disabled:opacity-60"
          >
            <Lock className="h-4 w-4" strokeWidth={1.75} />
            {busy ? "Signing in" : "Sign in to 2D Twin"}
          </button>
        </form>

        <div className="mt-4 border-t border-[#ECEEF2] pt-3 text-[11px] text-[#6E7684]">
          BACnet priorities 1–6 remain strictly read-only across all roles. Audit logs record every
          override and sign-in event.
        </div>
      </div>
    </div>
  );
};
