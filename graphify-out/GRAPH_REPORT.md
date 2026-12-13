# Graph Report - AtherBMS  (2026-12-14)

## Corpus Check
- Large corpus: 184 files · ~501,243 words. Semantic extraction will be expensive (many Claude tokens). Consider running on a subfolder.

## Summary
- 1842 nodes · 5030 edges · 84 communities (54 shown, 30 thin omitted)
- Extraction: 96% EXTRACTED · 4% INFERRED · 0% AMBIGUOUS · INFERRED: 188 edges (avg confidence: 0.92)
- Token cost: 0 input · 0 output

## Community Hubs (Navigation)
- FastAPI BMS Routes & Snapshots
- Backend Auth & Async Sessions
- Android DataStore Preferences
- BACnet Priority & Mock Engine
- Android MainActivity & NavHost
- Vico Trends & Canvas UI
- Coroutines & StateFlow Plumbing
- SQLAlchemy Models & Hashing
- Backend Pytest & WS Tests
- Material 3 Theme & UI Components
- Room Offline Outbox Database
- InfluxDB Replay & Discovery
- Plant P&ID & CAD Floorplan UI
- Field Ops Modals & Actions
- HVAC FDD & Alarm Clustering
- mobile-android Cluster 15
- mobile-android Cluster 16
- mobile-android Cluster 17
- mobile-android Cluster 18
- docs Cluster 19
- mobile-android Cluster 20
- mobile-android Cluster 21
- mobile-android Cluster 22
- web-2d-twin Cluster 23
- mobile-android Cluster 24
- mobile-android Cluster 25
- mobile-android Cluster 26
- web-2d-twin Cluster 27
- docs Cluster 28
- mobile-android Cluster 29
- mobile-android Cluster 30
- sim-adapter Cluster 31
- mobile-android Cluster 32
- mobile-android Cluster 33
- mobile-android Cluster 34
- mobile-android Cluster 35
- mobile-android Cluster 36
- sim-adapter Cluster 37
- web-2d-twin Cluster 38
- backend Cluster 39
- backend Cluster 40
- mobile-android Cluster 41
- docs Cluster 42
- mobile-android Cluster 43
- mobile-android Cluster 44
- web-2d-twin Cluster 45
- docs Cluster 46
- web-2d-twin Cluster 47
- mobile-android Cluster 48
- mobile-android Cluster 49
- docs Cluster 50
- docs Cluster 52
- docs Cluster 53
- sim-adapter Cluster 54
- backend Cluster 55
- web-2d-twin Cluster 56
- backend Cluster 57
- mobile-android Cluster 58
- mobile-android Cluster 59
- backend Cluster 60
- mobile-android Cluster 62
- docs Cluster 63
- mobile-android Cluster 64
- sim-adapter Cluster 65
- sim-adapter Cluster 66
- mobile-android Cluster 67
- mobile-android Cluster 68
- docs Cluster 69
- mobile-android Cluster 71
- sim-adapter Cluster 72
- backend Cluster 73
- backend Cluster 82
- sim-adapter Cluster 83

## God Nodes (most connected - your core abstractions)
1. `RemoteHospitalBmsRepository` - 61 edges
2. `MockHospitalBmsRepository` - 55 edges
3. `HybridBmsRepository` - 46 edges
4. `BmsRepository` - 40 edges
5. `BmsViewModel` - 39 edges
6. `AlarmPriority` - 36 edges
7. `BuildingSnapshot` - 36 edges
8. `AetherCard()` - 36 edges
9. `Point` - 33 edges
10. `build_building_snapshot()` - 32 edges

## Surprising Connections (you probably didn't know these)
- `generate_openapi_spec()` --calls--> `create_app()`  [INFERRED]
  docs/contracts/export_openapi.py → backend/app/main.py
- `replay_rows()` --indirect_call--> `client()`  [INFERRED]
  sim-adapter/influx_replay.py → backend/tests/conftest.py
- `test_boptest_lifecycle_overwrites_relinquish_and_stop()` --indirect_call--> `client()`  [INFERRED]
  sim-adapter/tests/test_boptest_bridge.py → backend/tests/conftest.py
- `login()` --uses--> `User`  [INFERRED]
  backend/app/api/auth.py → backend/app/db/models.py
- `login()` --uses--> `LoginRequest`  [INFERRED]
  backend/app/api/auth.py → backend/app/schemas/bms.py

## Import Cycles
- None detected.

## Communities (84 total, 30 thin omitted)

### Community 0 - "FastAPI BMS Routes & Snapshots"
Cohesion: 0.07
Nodes (50): acknowledge_alarm(), create_ticket(), get_building_snapshot(), get_floor_snapshot(), get_point_trends(), list_audit_logs(), list_equipment(), list_floors() (+42 more)

### Community 1 - "Backend Auth & Async Sessions"
Cohesion: 0.05
Nodes (19): login(), telemetry_websocket(), get_settings(), Settings, create_access_token(), decode_access_token(), get_current_user(), require_roles() (+11 more)

### Community 2 - "Android DataStore Preferences"
Cohesion: 0.05
Nodes (5): HybridBmsRepository, BmsPreferencesStore, BmsSettingsStorage, Keys, PersistedAuthSession

### Community 3 - "BACnet Priority & Mock Engine"
Cohesion: 0.10
Nodes (22): LiveTrendSeriesBundle, SnapshotDtoMapper, ZoneClinicalSpec, AhuUnit, AuditLogEntry, BacnetPriorityArray, BacnetPrioritySlot, BmsAlarm (+14 more)

### Community 4 - "Android MainActivity & NavHost"
Cohesion: 0.05
Nodes (15): AetherBmsRootApp(), MainActivity, AetherFloatingBottomBar(), AetherTopAppBar(), BottomNavTab, ALARMS, FIELD_OPS, FLOORPLAN (+7 more)

### Community 5 - "Vico Trends & Canvas UI"
Cohesion: 0.05
Nodes (3): FaceplateMetricColumn(), ZoneFaceplateBottomSheet(), ZoneMiniTrendCanvas()

### Community 6 - "Coroutines & StateFlow Plumbing"
Cohesion: 0.10
Nodes (22): ConnectionMode, LIVE_SIM, OFFLINE_QUEUE, FloorEquipmentItem, FloorSummary, OfflineCommand, RelinquishDuration, HOUR_1 (+14 more)

### Community 7 - "SQLAlchemy Models & Hashing"
Cohesion: 0.11
Nodes (20): hash_secret(), AttendanceLog, Base, Equipment, EquipmentEdge, Floor, PmLog, Point (+12 more)

### Community 8 - "Backend Pytest & WS Tests"
Cohesion: 0.09
Nodes (13): auth_headers(), test_mqtt_sparkplug_ndeath_marks_points_stale(), test_snapshot_trends_tickets_pm_and_audit_endpoints(), test_websocket_requires_jwt_and_streams_initial_frame(), test_invalid_credentials_and_missing_jwt(), test_login_all_four_roles(), test_mechanic_is_blocked_from_p8_and_p1_alarm_ack(), test_floor_ahu_priority_8_override_and_fdd_tank_ot_alarms() (+5 more)

### Community 10 - "Room Offline Outbox Database"
Cohesion: 0.11
Nodes (6): CachedSnapshotEntity, OfflineDatabase, OfflineOutboxDao, PendingAckEntity, PendingPmLogEntity, PendingTicketEntity

### Community 11 - "InfluxDB Replay & Discovery"
Cohesion: 0.11
Nodes (23): build_discovery_report(), detect_file_format(), _detect_unit_from_name(), discover_directory(), discover_directory_summaries(), DiscoveryFileSummary, generate_draft_point_map(), inspect_influx_file_summary() (+15 more)

### Community 12 - "Plant P&ID & CAD Floorplan UI"
Cohesion: 0.07
Nodes (4): color(), pillBgColor(), textColor(), tintColor()

### Community 13 - "Field Ops Modals & Actions"
Cohesion: 0.07
Nodes (6): CreateWorkOrderDialog(), QrAssetScannerModal(), TicketDraft, FieldOpsScreen(), WorkOrderCard(), WorkOrderFilterChip()

### Community 14 - "HVAC FDD & Alarm Clustering"
Cohesion: 0.08
Nodes (8): Alarm, compute_plant_kpis(), FddEngine, PlantKpis, MqttSparkplugBridge, test_compute_plant_kpis_formula_and_guard(), test_efficiency_drift_and_nicu_clinical_breach(), test_low_delta_t_triggers_after_three_steps_and_suppresses_downstream_alarms()

### Community 15 - "mobile-android Cluster 15"
Cohesion: 0.08
Nodes (5): BacnetPriorityArrayCard(), formatVal(), SafeControlConfirmDialog(), CompactReadingField(), PmChecklistCard()

### Community 16 - "mobile-android Cluster 16"
Cohesion: 0.12
Nodes (11): AetherCard(), IsaAlarmShapeBadge(), IsaDeviationBar(), IsaStatusPill(), EquipmentStripRowCard(), FloorplanScreen(), ZoneBlueprintLabel(), ZoneOverlayPlacement (+3 more)

### Community 17 - "mobile-android Cluster 17"
Cohesion: 0.07
Nodes (5): AndroidNetworkConnectivityObserver, NetworkConnectivityObserver, onAvailable(), onCapabilitiesChanged(), onLost()

### Community 18 - "mobile-android Cluster 18"
Cohesion: 0.07
Nodes (14): ControlModeFilter, ALL, AUTO_RECIPE, FAULT, MANUAL_P8, WorkOrderStatus, CLOSED, IN_PROGRESS (+6 more)

### Community 19 - "docs Cluster 19"
Cohesion: 0.10
Nodes (6): generate_openapi_spec(), main(), FloorZoneSpec, get_multifloor_zone_specs(), synthesize_multifloor_metrics(), test_multifloor_synthesis_covers_all_15_levels_and_ot_panels()

### Community 22 - "mobile-android Cluster 22"
Cohesion: 0.11
Nodes (3): AuditReportExporter, Factory, AuditReportExporterTest

### Community 23 - "web-2d-twin Cluster 23"
Cohesion: 0.12
Nodes (20): AnimatedFlowEdge(), HvacFlowEdgeData, ChillerAsset(), ChillerAssetProps, MainAhuAsset(), MainAhuAssetProps, PrimaryPumpAsset(), PrimaryPumpAssetProps (+12 more)

### Community 25 - "mobile-android Cluster 25"
Cohesion: 0.21
Nodes (24): AhuDto, AlarmAckRequestDto, AlarmDto, AttendanceRequestDto, AttendanceResponseDto, ChillerDto, ClinicalZoneDto, CommandAckResponseDto (+16 more)

### Community 26 - "mobile-android Cluster 26"
Cohesion: 0.09
Nodes (4): BmsApiException, createDefaultKtorClient(), KtorTelemetryWebSocketClient, KtorApiAndWebSocketTest

### Community 27 - "web-2d-twin Cluster 27"
Cohesion: 0.17
Nodes (23): isZoneOutOfEnvelope(), ZONE_ENVELOPE_LIMITS, CadBed(), CadCoreShafts(), CadMriGantry(), CadOtSuiteTable(), CadSwingDoor(), FloorCadBlueprint() (+15 more)

### Community 28 - "docs Cluster 28"
Cohesion: 0.09
Nodes (26): pattern, qos, schema, pattern, qos, schema, pattern, qos (+18 more)

### Community 29 - "mobile-android Cluster 29"
Cohesion: 0.15
Nodes (18): AetherVicoLineChart(), buildSmoothBezierPaths(), ChwsVsChwrAnalyticsCard(), InteractiveTemperatureAreaChart(), PlantEfficiencyKwTrCard(), TrendLegendDot(), ZoneComfortComplianceCard(), ZoneTempAndRhTrendsCard() (+10 more)

### Community 30 - "mobile-android Cluster 30"
Cohesion: 0.13
Nodes (6): EquipmentGroupHeader(), EquipmentListCard(), PlantAssetRowModel, PlantPidSchematicCanvas(), PlantScreen(), AetherTelemetryType

### Community 31 - "sim-adapter Cluster 31"
Cohesion: 0.13
Nodes (4): BoptestSimulationBridge, _execute_loop(), _listen_commands(), unwrap_boptest_payload()

### Community 32 - "mobile-android Cluster 32"
Cohesion: 0.14
Nodes (10): DetailMetric, EquipmentDetailScreen(), EquipmentSubTab, ALARMS, CONTROLS, OVERVIEW, TRENDS, PerformanceStatRow() (+2 more)

### Community 34 - "mobile-android Cluster 34"
Cohesion: 0.13
Nodes (11): InMemorySyncRepository, OfflineSyncQueueItem, SyncEntityType, ALARM_ACK, PM_LOG, WORK_ORDER, SyncItemStatus, FAILED (+3 more)

### Community 37 - "sim-adapter Cluster 37"
Cohesion: 0.15
Nodes (11): apply_low_delta_t_fault(), _stream(), test_unit_conversions_exact(), c_to_k(), denormalize_to_si(), frac_to_pct(), k_to_c(), m3s_to_lps() (+3 more)

### Community 38 - "web-2d-twin Cluster 38"
Cohesion: 0.27
Nodes (19): acknowledgeAlarm(), BmsApiError, buildWsUrl(), DEMO_USERS, downloadAuditReport(), fetchAuditLogs(), fetchEquipment(), fetchFloors() (+11 more)

### Community 39 - "backend Cluster 39"
Cohesion: 0.17
Nodes (9): export_audit_logs_report(), AuditLog, AuditReportContext, _build_sheet_xml(), build_written_narrative(), _col_ref(), _format_audit_row(), render_audit_report_csv() (+1 more)

### Community 40 - "backend Cluster 40"
Cohesion: 0.19
Nodes (8): utcnow(), apply_priority_override(), _normalize_slots(), record_audit(), relinquish_priority_slot(), resolve_priority_array(), sweep_expired_overrides(), test_resolve_priority_array_lowest_slot_wins_and_fallback()

### Community 42 - "docs Cluster 42"
Cohesion: 0.11
Nodes (18): type, type, additionalProperties, properties, required, type, format, type (+10 more)

### Community 43 - "mobile-android Cluster 43"
Cohesion: 0.17
Nodes (8): BmsNetworkJson, BmsTelemetryWebSocketClient, MockTelemetryWebSocketClient, WebSocketConnectionState, CONNECTED, CONNECTING, DISCONNECTED, MOCK_LOOPBACK

### Community 44 - "mobile-android Cluster 44"
Cohesion: 0.12
Nodes (3): FakeConnectivityObserver, FakeSettingsStorage, FakeWebSocketClient

### Community 45 - "web-2d-twin Cluster 45"
Cohesion: 0.13
Nodes (13): FloorSwitcherBarProps, MultiFloorCadCanvasProps, AhuDto, ChillerDto, CommandAckResponseDto, FloorSummaryDto, HeatPumpDto, PointTrendsResponseDto (+5 more)

### Community 46 - "docs Cluster 46"
Cohesion: 0.12
Nodes (17): enum, type, type, format, type, type, properties, activate (+9 more)

### Community 47 - "web-2d-twin Cluster 47"
Cohesion: 0.19
Nodes (11): App(), ControlInspectorDrawer(), FloorSwitcherBar(), HospitalFloorCard(), LoginGate(), PlantSchematicCard(), TemperatureTrendCard(), TemperatureTrendCardProps (+3 more)

### Community 48 - "mobile-android Cluster 48"
Cohesion: 0.21
Nodes (9): CadRoomBox, drawB2Equipment(), drawBedIcon(), drawCoreShafts(), drawMriGantry(), drawOtTableAndBoom(), drawPlantEquipment(), MultiFloorBlueprintViewport() (+1 more)

### Community 50 - "docs Cluster 50"
Cohesion: 0.13
Nodes (14): $defs, PriorityCommandPayload, SparkplugDeathPayload, description, $id, additionalProperties, description, required (+6 more)

### Community 52 - "docs Cluster 52"
Cohesion: 0.15
Nodes (13): type, additionalProperties, description, properties, required, type, CanonicalTelemetryPayload, additionalProperties (+5 more)

### Community 53 - "docs Cluster 53"
Cohesion: 0.15
Nodes (13): SparkplugBirthPayload, enum, type, mode, testcase, timestamp, additionalProperties, properties (+5 more)

### Community 54 - "sim-adapter Cluster 54"
Cohesion: 0.23
Nodes (7): main(), PointMappingConfig, _load_cfg(), test_boptest_lifecycle_overwrites_relinquish_and_stop(), test_mock_physics_dry_run_and_fault_injection(), test_bridge_stages_multifloor_priority_8_override(), test_point_mapping_yaml_loads_all_controls_and_telemetry()

### Community 55 - "backend Cluster 55"
Cohesion: 0.22
Nodes (4): _json_type(), upgrade(), _json_type(), upgrade()

### Community 56 - "web-2d-twin Cluster 56"
Cohesion: 0.29
Nodes (9): ControlInspectorDrawerProps, EXPIRY_OPTIONS, LoginGateProps, ROLE_SCOPE, SchematicSelection, ConnectionHealth, AuditLogDto, BuildingSnapshotDto (+1 more)

### Community 57 - "backend Cluster 57"
Cohesion: 0.24
Nodes (3): do_run_migrations(), run_async_migrations(), run_migrations_online()

### Community 58 - "mobile-android Cluster 58"
Cohesion: 0.22
Nodes (7): FaultScenario, AHU_AUTO_RECIPE, CH01_MIN_OFF_P6, LOW_DELTA_T_SYNDROME, NICU_HIGH_RH_P1, NICU_RH_LOW_P1, RESTORE_NOMINAL

### Community 63 - "docs Cluster 63"
Cohesion: 0.29
Nodes (7): const, type, node_id, status, properties, enum, type

### Community 64 - "mobile-android Cluster 64"
Cohesion: 0.29
Nodes (5): AlarmPriority, P1_CRITICAL, P2_HIGH, P3_MEDIUM, P4_INFO

### Community 66 - "sim-adapter Cluster 66"
Cohesion: 0.38
Nodes (3): test_discovery_annotated_csv_plain_csv_and_line_protocol(), test_playback_speed_timestamp_scaling(), test_replay_with_fault_injection_does_not_modify_raw_files()

### Community 67 - "mobile-android Cluster 67"
Cohesion: 0.40
Nodes (3): LoginRequestDto, PointOverrideRequestDto, TokenResponseDto

### Community 69 - "docs Cluster 69"
Cohesion: 0.50
Nodes (4): pattern, qos, schema, sparkplug_dbirth

## Knowledge Gaps
- **145 isolated node(s):** `aetherbms-backend`, `$schema`, `$id`, `title`, `description` (+140 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 646 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **30 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `WebSocketConnectionState` connect `mobile-android Cluster 43` to `mobile-android Cluster 33`, `Android DataStore Preferences`, `mobile-android Cluster 36`, `Android MainActivity & NavHost`, `Coroutines & StateFlow Plumbing`, `Material 3 Theme & UI Components`, `mobile-android Cluster 41`, `mobile-android Cluster 44`, `mobile-android Cluster 18`, `mobile-android Cluster 26`?**
  _High betweenness centrality (0.092) - this node is a cross-community bridge._
- **Why does `RemoteHospitalBmsRepository` connect `mobile-android Cluster 33` to `Android DataStore Preferences`, `mobile-android Cluster 34`, `BACnet Priority & Mock Engine`, `mobile-android Cluster 36`, `Coroutines & StateFlow Plumbing`, `mobile-android Cluster 70`, `mobile-android Cluster 35`, `Material 3 Theme & UI Components`, `Room Offline Outbox Database`, `mobile-android Cluster 43`, `mobile-android Cluster 41`, `mobile-android Cluster 44`, `mobile-android Cluster 80`, `mobile-android Cluster 17`, `mobile-android Cluster 51`, `mobile-android Cluster 24`?**
  _High betweenness centrality (0.059) - this node is a cross-community bridge._
- **Why does `HybridBmsRepository` connect `Android DataStore Preferences` to `mobile-android Cluster 33`, `mobile-android Cluster 34`, `BACnet Priority & Mock Engine`, `mobile-android Cluster 36`, `Coroutines & StateFlow Plumbing`, `Room Offline Outbox Database`, `mobile-android Cluster 43`, `mobile-android Cluster 49`, `mobile-android Cluster 17`, `mobile-android Cluster 20`, `mobile-android Cluster 21`, `mobile-android Cluster 22`, `mobile-android Cluster 26`?**
  _High betweenness centrality (0.051) - this node is a cross-community bridge._
- **What connects `aetherbms-backend`, `$schema`, `$id` to the rest of the system?**
  _145 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `FastAPI BMS Routes & Snapshots` be split into smaller, more focused modules?**
  _Cohesion score 0.06913367756741251 - nodes in this community are weakly interconnected._
- **Should `Backend Auth & Async Sessions` be split into smaller, more focused modules?**
  _Cohesion score 0.04908675799086758 - nodes in this community are weakly interconnected._
- **Should `Android DataStore Preferences` be split into smaller, more focused modules?**
  _Cohesion score 0.05182443151771549 - nodes in this community are weakly interconnected._