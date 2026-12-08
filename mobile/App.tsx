import React, { useCallback, useEffect, useMemo, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  KeyboardAvoidingView,
  Linking,
  Modal,
  Platform,
  Pressable,
  RefreshControl,
  SafeAreaView,
  ScrollView,
  StatusBar,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";
import { StatusBar as ExpoStatusBar } from "expo-status-bar";
import {
  createAppointment,
  getAppointments,
  getErrorMessage,
  getInvoices,
  getVehicles,
} from "./src/api";
import { connectToAppointmentUpdates } from "./src/realtime";
import { Appointment, Invoice, Vehicle } from "./src/types";

type Tab = "appointments" | "history" | "invoices";
type LoadState = { loading: boolean; error: string | null };

const COLORS = {
  ink: "#17243a",
  muted: "#728096",
  blue: "#315efb",
  paleBlue: "#edf2ff",
  background: "#f5f7fb",
  border: "#e5eaf2",
  green: "#18845b",
  paleGreen: "#e6f5ee",
  amber: "#a56812",
  paleAmber: "#fff4df",
  white: "#ffffff",
  red: "#bd4040",
};

const finishedStatus = (value: unknown) =>
  /finish|complete|done|ready|closed|repaired|finaliz/i.test(String(value ?? ""));

function identifier(item: { id?: string | number; vehicleId?: string | number }) {
  return item.id ?? item.vehicleId;
}

function vehicleName(vehicle?: Vehicle | string | null): string {
  if (typeof vehicle === "string") return vehicle;
  if (!vehicle) return "Vehicle";
  const make = vehicle.make ?? vehicle.brand ?? "";
  const model = vehicle.model ?? "";
  const plate = vehicle.licensePlate ?? vehicle.registrationNumber ?? vehicle.plate;
  const label = [make, model].filter(Boolean).join(" ");
  return [label || "Vehicle", plate].filter(Boolean).join(" · ");
}

function formatDate(value?: string): string {
  if (!value) return "Date not set";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleString([], { dateStyle: "medium", timeStyle: "short" });
}

function statusStyle(status?: string) {
  if (finishedStatus(status)) return { backgroundColor: COLORS.paleGreen, color: COLORS.green };
  if (/cancel|reject|fail/i.test(status ?? ""))
    return { backgroundColor: "#fdeceb", color: COLORS.red };
  return { backgroundColor: COLORS.paleAmber, color: COLORS.amber };
}

function ChoiceChip({
  label,
  selected,
  onPress,
}: {
  label: string;
  selected: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ selected }}
      onPress={onPress}
      style={[styles.chip, selected && styles.chipSelected]}
    >
      <Text style={[styles.chipText, selected && styles.chipTextSelected]}>{label}</Text>
    </Pressable>
  );
}

function EmptyState({ title, message }: { title: string; message: string }) {
  return (
    <View style={styles.empty}>
      <Text style={styles.emptyIcon}>✦</Text>
      <Text style={styles.emptyTitle}>{title}</Text>
      <Text style={styles.emptyText}>{message}</Text>
    </View>
  );
}

export default function App() {
  const [vehicles, setVehicles] = useState<Vehicle[]>([]);
  const [appointments, setAppointments] = useState<Appointment[]>([]);
  const [invoices, setInvoices] = useState<Invoice[]>([]);
  const [resourceState, setResourceState] = useState<Record<string, LoadState>>({
    vehicles: { loading: true, error: null },
    appointments: { loading: true, error: null },
    invoices: { loading: true, error: null },
  });
  const [refreshing, setRefreshing] = useState(false);
  const [tab, setTab] = useState<Tab>("appointments");
  const [vehicleFilter, setVehicleFilter] = useState<string>("all");
  const [statusFilter, setStatusFilter] = useState("all");
  const [formOpen, setFormOpen] = useState(false);
  const [saving, setSaving] = useState(false);
  const [selectedVehicle, setSelectedVehicle] = useState<string | number | null>(null);
  const [scheduledAt, setScheduledAt] = useState(() => {
    const date = new Date(Date.now() + 24 * 60 * 60 * 1000);
    date.setMinutes(0, 0, 0);
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(
      date.getDate(),
    ).padStart(2, "0")}T${String(date.getHours()).padStart(2, "0")}:${String(
      date.getMinutes(),
    ).padStart(2, "0")}`;
  });
  const [symptoms, setSymptoms] = useState("");
  const [obdCodes, setObdCodes] = useState("");

  const loadResource = useCallback(
    async <T,>(
      key: "vehicles" | "appointments" | "invoices",
      loader: () => Promise<T[]>,
      setter: (value: T[]) => void,
    ) => {
      setResourceState((state) => ({
        ...state,
        [key]: { loading: true, error: null },
      }));
      try {
        setter(await loader());
        setResourceState((state) => ({
          ...state,
          [key]: { loading: false, error: null },
        }));
      } catch (error) {
        setResourceState((state) => ({
          ...state,
          [key]: { loading: false, error: getErrorMessage(error) },
        }));
      }
    },
    [],
  );

  const loadAll = useCallback(async () => {
    await Promise.all([
      loadResource("vehicles", () => getVehicles<Vehicle>(), setVehicles),
      loadResource("appointments", () => getAppointments<Appointment>(), setAppointments),
      loadResource("invoices", () => getInvoices<Invoice>(), setInvoices),
    ]);
  }, [loadResource]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const onLiveNotice = useCallback(
    (notice: unknown) => {
      const record =
        notice && typeof notice === "object"
          ? (notice as Record<string, unknown>)
          : { message: notice };
      const status = String(
        record.status ?? record.repairStatus ?? record.event ?? record.eventType ?? record.type ?? "",
      );
      const message = String(record.message ?? record.description ?? "");
      if (finishedStatus(status) || /repair.{0,20}(finish|complete|ready)|ready for pickup/i.test(message)) {
        const detail = message || "Your vehicle repair has been marked complete.";
        Alert.alert("Repair complete", detail, [{ text: "Got it" }]);
      }
      void loadAll();
    },
    [loadAll],
  );

  useEffect(() => connectToAppointmentUpdates(onLiveNotice), [onLiveNotice]);

  const refresh = useCallback(async () => {
    setRefreshing(true);
    await loadAll();
    setRefreshing(false);
  }, [loadAll]);

  const tabRecords = useMemo(() => {
    if (tab === "invoices") return invoices;
    if (tab === "history") return appointments.filter((item) => finishedStatus(item.status));
    return appointments;
  }, [appointments, invoices, tab]);

  const statuses = useMemo(
    () =>
      Array.from(
        new Set(tabRecords.map((item) => String(item.status ?? "Scheduled")).filter(Boolean)),
      ),
    [tabRecords],
  );

  const visibleRecords = useMemo(() => {
    return tabRecords.filter((item) => {
      const itemVehicleId =
        item.vehicleId ??
        (typeof item.vehicle === "object" && item.vehicle ? identifier(item.vehicle) : undefined);
      const matchesVehicle =
        vehicleFilter === "all" || String(itemVehicleId ?? "") === vehicleFilter;
      const matchesStatus =
        statusFilter === "all" ||
        String(item.status ?? "Scheduled").toLowerCase() === statusFilter.toLowerCase();
      return matchesVehicle && matchesStatus;
    });
  }, [statusFilter, tabRecords, vehicleFilter]);

  const openNewAppointment = () => {
    setSelectedVehicle(vehicles[0] ? identifier(vehicles[0]) ?? null : null);
    setFormOpen(true);
  };

  const submitAppointment = async () => {
    if (selectedVehicle === null || selectedVehicle === undefined) {
      Alert.alert("Choose a vehicle", "Add a vehicle to your account before booking.");
      return;
    }
    if (!symptoms.trim()) {
      Alert.alert("Describe the issue", "Add a short description of the symptoms.");
      return;
    }
    const date = new Date(scheduledAt);
    if (!scheduledAt.trim() || Number.isNaN(date.getTime())) {
      Alert.alert("Check the date", "Use the format YYYY-MM-DDTHH:mm.");
      return;
    }
    setSaving(true);
    try {
      await createAppointment({
        vehicleId: selectedVehicle,
        scheduledAt: date.toISOString(),
        clientSymptoms: symptoms.trim(),
        rawObdCodes: obdCodes.trim(),
      });
      setFormOpen(false);
      setSymptoms("");
      setObdCodes("");
      setTab("appointments");
      setStatusFilter("all");
      await loadAll();
      Alert.alert("Request sent", "Your appointment request has been submitted.");
    } catch (error) {
      Alert.alert("Could not book", getErrorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  const emailDocument = async (invoice: Invoice) => {
    const invoiceId = invoice.id ?? invoice.invoiceId ?? "service";
    const kind = /estimate|quote/i.test(String(invoice.type ?? invoice.status ?? ""))
      ? "Estimate"
      : "Invoice";
    const amount = invoice.total ?? invoice.amount;
    const details = [
      `${kind} ${invoiceId}`,
      amount !== undefined ? `Amount: ${invoice.currency ?? "$"}${amount}` : "",
      invoice.createdAt ? `Date: ${formatDate(invoice.createdAt)}` : "",
    ].filter(Boolean);
    const recipient = invoice.clientEmail ?? invoice.email ?? "";
    const url = `mailto:${encodeURIComponent(recipient)}?subject=${encodeURIComponent(
      `${kind} ${invoiceId} - Garage service`,
    )}&body=${encodeURIComponent(`Hello,\n\nPlease find the ${kind.toLowerCase()} details below:\n${details.join(
      "\n",
    )}\n\nThank you.`)}`;
    try {
      await Linking.openURL(url);
    } catch {
      Alert.alert("Email unavailable", "No email app is available on this device.");
    }
  };

  const currentKey = tab === "invoices" ? "invoices" : "appointments";
  const currentState = resourceState[currentKey];
  const showInitialLoading = currentState.loading && (tab === "invoices" ? invoices : appointments).length === 0;
  const vehicleLabel = (id: string) => {
    const found = vehicles.find((vehicle) => String(identifier(vehicle) ?? "") === id);
    return found ? vehicleName(found) : "Vehicle";
  };

  return (
    <SafeAreaView style={styles.safe}>
      <ExpoStatusBar style="dark" />
      <View style={styles.top}>
        <View>
          <Text style={styles.eyebrow}>GARAGE COMPANION</Text>
          <Text style={styles.heading}>Your garage,{"\n"}in your pocket.</Text>
        </View>
        <Pressable accessibilityLabel="Refresh" onPress={refresh} style={styles.refreshButton}>
          <Text style={styles.refreshGlyph}>↻</Text>
        </Pressable>
      </View>

      <View style={styles.tabBar}>
        {([
          ["appointments", "Appointments"],
          ["history", "Service history"],
          ["invoices", "Documents"],
        ] as [Tab, string][]).map(([key, label]) => (
          <Pressable
            key={key}
            accessibilityRole="tab"
            accessibilityState={{ selected: tab === key }}
            onPress={() => {
              setTab(key);
              setStatusFilter("all");
            }}
            style={[styles.tab, tab === key && styles.tabActive]}
          >
            <Text style={[styles.tabText, tab === key && styles.tabTextActive]}>{label}</Text>
          </Pressable>
        ))}
      </View>

      <ScrollView
        contentContainerStyle={styles.content}
        refreshControl={<RefreshControl refreshing={refreshing} onRefresh={refresh} tintColor={COLORS.blue} />}
        keyboardShouldPersistTaps="handled"
      >
        {tab !== "invoices" && (
          <View style={styles.heroCard}>
            <View style={styles.heroCopy}>
              <Text style={styles.heroEyebrow}>KEEP YOUR CAR MOVING</Text>
              <Text style={styles.heroTitle}>Need a check-up?</Text>
              <Text style={styles.heroBody}>Tell us what’s going on and book a visit.</Text>
              <Pressable onPress={openNewAppointment} style={styles.primaryButton}>
                <Text style={styles.primaryButtonText}>＋  Book an appointment</Text>
              </Pressable>
            </View>
            <Text style={styles.heroIcon}>🚘</Text>
          </View>
        )}

        <View style={styles.sectionHeading}>
          <View>
            <Text style={styles.sectionTitle}>
              {tab === "appointments"
                ? "Upcoming & active"
                : tab === "history"
                  ? "Service history"
                  : "Invoices & estimates"}
            </Text>
            <Text style={styles.sectionSubtitle}>
              {tab === "invoices"
                ? "Review a document or send it by email."
                : "Filter by vehicle or current status."}
            </Text>
          </View>
          <Text style={styles.countText}>{tabRecords.length} total</Text>
        </View>

        <Text style={styles.filterLabel}>VEHICLE</Text>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chipRow}>
          <ChoiceChip label="All vehicles" selected={vehicleFilter === "all"} onPress={() => setVehicleFilter("all")} />
          {vehicles.map((vehicle, index) => {
            const id = String(identifier(vehicle) ?? index);
            return (
              <ChoiceChip
                key={id}
                label={vehicleName(vehicle)}
                selected={vehicleFilter === id}
                onPress={() => setVehicleFilter(id)}
              />
            );
          })}
        </ScrollView>

        <Text style={styles.filterLabel}>STATUS</Text>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chipRow}>
          <ChoiceChip label="All statuses" selected={statusFilter === "all"} onPress={() => setStatusFilter("all")} />
          {statuses.map((status) => (
            <ChoiceChip
              key={status}
              label={status}
              selected={statusFilter.toLowerCase() === status.toLowerCase()}
              onPress={() => setStatusFilter(status)}
            />
          ))}
        </ScrollView>

        {currentState.error && (
          <View style={styles.errorCard}>
            <Text style={styles.errorTitle}>Couldn’t load {tab === "invoices" ? "documents" : "appointments"}</Text>
            <Text style={styles.errorText}>{currentState.error}</Text>
            <Pressable onPress={refresh} style={styles.retryButton}>
              <Text style={styles.retryText}>Try again</Text>
            </Pressable>
          </View>
        )}

        {showInitialLoading ? (
          <View style={styles.loading}>
            <ActivityIndicator size="large" color={COLORS.blue} />
            <Text style={styles.loadingText}>Getting things ready…</Text>
          </View>
        ) : visibleRecords.length === 0 ? (
          <EmptyState
            title={currentState.error ? "No information to show" : "Nothing here yet"}
            message={
              currentState.error
                ? "Try again when your connection is back."
                : tab === "invoices"
                  ? "Invoices and estimates will appear here when they’re ready."
                  : tab === "history"
                    ? "Completed visits will show up here after your repair is finished."
                    : "No appointments match these filters. Book a visit to get started."
            }
          />
        ) : (
          <View style={styles.cards}>
            {visibleRecords.map((item, index) => {
              const record = item as Appointment & Invoice;
              const id = record.id ?? record.appointmentId ?? record.invoiceId ?? `record-${index}`;
              const status = String(record.status ?? (tab === "invoices" ? "Available" : "Scheduled"));
              const vehicleId =
                record.vehicleId ??
                (typeof record.vehicle === "object" && record.vehicle
                  ? identifier(record.vehicle)
                  : undefined);
              const displayVehicle =
                typeof record.vehicle === "string" || typeof record.vehicle === "object"
                  ? vehicleName(record.vehicle as Vehicle | string)
                  : vehicleLabel(String(vehicleId ?? ""));
              const isInvoice = tab === "invoices";
              const symptomsText =
                typeof record.clientSymptoms === "string" ? record.clientSymptoms : undefined;
              return (
                <View key={String(id)} style={styles.recordCard}>
                  <View style={styles.recordTop}>
                    <View style={styles.recordIconWrap}>
                      <Text style={styles.recordIcon}>{isInvoice ? "▤" : "⌁"}</Text>
                    </View>
                    <View style={styles.recordMain}>
                      <Text style={styles.recordTitle} numberOfLines={1}>
                        {isInvoice
                          ? `${/estimate|quote/i.test(String(record.type ?? "")) ? "Estimate" : "Invoice"} ${id}`
                          : displayVehicle}
                      </Text>
                      <Text style={styles.recordSub}>
                        {isInvoice
                          ? `${displayVehicle}${record.createdAt ? ` · ${formatDate(record.createdAt)}` : ""}`
                          : formatDate(record.scheduledAt)}
                      </Text>
                    </View>
                    <Text style={[styles.statusPill, { backgroundColor: statusStyle(status).backgroundColor, color: statusStyle(status).color }]}>
                      {status}
                    </Text>
                  </View>
                  {symptomsText ? <Text style={styles.symptoms} numberOfLines={2}>{symptomsText}</Text> : null}
                  {record.rawObdCodes ? (
                    <Text style={styles.codeLine}>
                      OBD-II · {Array.isArray(record.rawObdCodes) ? record.rawObdCodes.join(", ") : record.rawObdCodes}
                    </Text>
                  ) : null}
                  {isInvoice ? (
                    <View style={styles.documentBottom}>
                      <Text style={styles.amount}>
                        {record.total ?? record.amount
                          ? `${record.currency ?? "$"}${record.total ?? record.amount}`
                          : "Service document"}
                      </Text>
                      <Pressable onPress={() => void emailDocument(record)} style={styles.emailButton}>
                        <Text style={styles.emailButtonText}>✉  Email</Text>
                      </Pressable>
                    </View>
                  ) : null}
                </View>
              );
            })}
          </View>
        )}
        <View style={styles.footer}><Text style={styles.footerText}>Need help? Your garage is just a call away.</Text></View>
      </ScrollView>

      <Modal visible={formOpen} animationType="slide" presentationStyle="pageSheet" onRequestClose={() => setFormOpen(false)}>
        <SafeAreaView style={styles.modalSafe}>
          <KeyboardAvoidingView
            style={styles.modalContainer}
            behavior={Platform.OS === "ios" ? "padding" : undefined}
          >
            <View style={styles.modalHeader}>
              <View>
                <Text style={styles.eyebrow}>NEW SERVICE REQUEST</Text>
                <Text style={styles.modalTitle}>Book an appointment</Text>
              </View>
              <Pressable onPress={() => setFormOpen(false)} style={styles.closeButton}>
                <Text style={styles.closeText}>×</Text>
              </Pressable>
            </View>
            <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={styles.formContent}>
              {resourceState.vehicles.error ? (
                <View style={styles.inlineError}>
                  <Text style={styles.errorText}>{resourceState.vehicles.error}</Text>
                  <Pressable onPress={() => void loadResource("vehicles", () => getVehicles<Vehicle>(), setVehicles)}>
                    <Text style={styles.retryText}>Retry</Text>
                  </Pressable>
                </View>
              ) : null}
              <Text style={styles.inputLabel}>VEHICLE</Text>
              {vehicles.length === 0 ? (
                <Text style={styles.formHint}>No vehicles found. Check your connection or add a vehicle to your account.</Text>
              ) : (
                <View style={styles.vehicleChoices}>
                  {vehicles.map((vehicle, index) => {
                    const id = identifier(vehicle) ?? index;
                    return (
                      <ChoiceChip
                        key={String(id)}
                        label={vehicleName(vehicle)}
                        selected={String(selectedVehicle) === String(id)}
                        onPress={() => setSelectedVehicle(id)}
                      />
                    );
                  })}
                </View>
              )}
              <Text style={styles.inputLabel}>PREFERRED DATE & TIME</Text>
              <TextInput
                value={scheduledAt}
                onChangeText={setScheduledAt}
                placeholder="YYYY-MM-DDTHH:mm"
                autoCapitalize="none"
                style={styles.textInput}
              />
              <Text style={styles.formHint}>Local time · for example 2026-09-18T10:30</Text>
              <Text style={styles.inputLabel}>WHAT’S GOING ON?</Text>
              <TextInput
                value={symptoms}
                onChangeText={setSymptoms}
                placeholder="Describe the symptoms or repair needed"
                multiline
                textAlignVertical="top"
                style={[styles.textInput, styles.multiline]}
              />
              <Text style={styles.inputLabel}>OBD-II CODES <Text style={styles.optional}>(optional)</Text></Text>
              <TextInput
                value={obdCodes}
                onChangeText={setObdCodes}
                placeholder="e.g. P0420, P0301"
                autoCapitalize="characters"
                style={styles.textInput}
              />
              <Text style={styles.formHint}>Separate multiple codes with commas or spaces.</Text>
              <Pressable
                disabled={saving || vehicles.length === 0}
                onPress={() => void submitAppointment()}
                style={[styles.submitButton, (saving || vehicles.length === 0) && styles.buttonDisabled]}
              >
                {saving ? <ActivityIndicator color={COLORS.white} /> : <Text style={styles.primaryButtonText}>Send appointment request</Text>}
              </Pressable>
            </ScrollView>
          </KeyboardAvoidingView>
        </SafeAreaView>
      </Modal>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: COLORS.background, paddingTop: Platform.OS === "android" ? StatusBar.currentHeight : 0 },
  top: { paddingHorizontal: 22, paddingTop: 16, paddingBottom: 17, flexDirection: "row", alignItems: "flex-start", justifyContent: "space-between" },
  eyebrow: { color: COLORS.blue, fontSize: 10, fontWeight: "800", letterSpacing: 1.7, marginBottom: 9 },
  heading: { color: COLORS.ink, fontSize: 29, lineHeight: 34, letterSpacing: -0.8, fontWeight: "800" },
  refreshButton: { width: 42, height: 42, marginTop: 4, borderRadius: 15, backgroundColor: COLORS.white, justifyContent: "center", alignItems: "center", borderWidth: 1, borderColor: COLORS.border },
  refreshGlyph: { color: COLORS.blue, fontSize: 25, lineHeight: 29 },
  tabBar: { flexDirection: "row", marginHorizontal: 17, padding: 4, borderRadius: 14, backgroundColor: "#e9edf4", marginBottom: 16 },
  tab: { flex: 1, minHeight: 37, borderRadius: 11, alignItems: "center", justifyContent: "center", paddingHorizontal: 5 },
  tabActive: { backgroundColor: COLORS.white, shadowColor: "#25395c", shadowOpacity: 0.08, shadowRadius: 6, elevation: 2 },
  tabText: { color: COLORS.muted, fontSize: 11, fontWeight: "700" },
  tabTextActive: { color: COLORS.ink },
  content: { paddingHorizontal: 18, paddingBottom: 35 },
  heroCard: { minHeight: 170, padding: 18, borderRadius: 20, backgroundColor: "#20375f", overflow: "hidden", flexDirection: "row", alignItems: "center", marginBottom: 24 },
  heroCopy: { flex: 1, zIndex: 1 },
  heroEyebrow: { color: "#b8caff", fontSize: 9, fontWeight: "800", letterSpacing: 1.4, marginBottom: 8 },
  heroTitle: { color: COLORS.white, fontWeight: "800", fontSize: 21, letterSpacing: -0.4 },
  heroBody: { color: "#d0d9eb", fontSize: 12, marginTop: 5, marginBottom: 15 },
  heroIcon: { fontSize: 46, marginLeft: -2, marginRight: -3 },
  primaryButton: { alignSelf: "flex-start", backgroundColor: COLORS.blue, paddingHorizontal: 14, paddingVertical: 11, borderRadius: 11 },
  primaryButtonText: { color: COLORS.white, fontSize: 12, fontWeight: "800" },
  sectionHeading: { flexDirection: "row", alignItems: "center", justifyContent: "space-between", marginBottom: 13 },
  sectionTitle: { color: COLORS.ink, fontSize: 18, fontWeight: "800", letterSpacing: -0.3 },
  sectionSubtitle: { color: COLORS.muted, fontSize: 11, marginTop: 4 },
  countText: { color: COLORS.muted, fontSize: 11, fontWeight: "700" },
  filterLabel: { color: "#8a96a8", fontSize: 9, fontWeight: "800", letterSpacing: 1.2, marginTop: 10, marginBottom: 7 },
  chipRow: { paddingRight: 4, gap: 7, paddingBottom: 2 },
  chip: { paddingHorizontal: 12, paddingVertical: 8, borderRadius: 20, backgroundColor: COLORS.white, borderWidth: 1, borderColor: COLORS.border, marginRight: 1 },
  chipSelected: { backgroundColor: COLORS.paleBlue, borderColor: "#c5d2ff" },
  chipText: { color: COLORS.muted, fontSize: 11, fontWeight: "700" },
  chipTextSelected: { color: COLORS.blue },
  cards: { gap: 10, marginTop: 16 },
  recordCard: { backgroundColor: COLORS.white, borderRadius: 16, padding: 14, borderWidth: 1, borderColor: COLORS.border },
  recordTop: { flexDirection: "row", alignItems: "center" },
  recordIconWrap: { width: 38, height: 38, borderRadius: 12, backgroundColor: COLORS.paleBlue, alignItems: "center", justifyContent: "center", marginRight: 10 },
  recordIcon: { color: COLORS.blue, fontSize: 22, fontWeight: "700" },
  recordMain: { flex: 1, paddingRight: 5 },
  recordTitle: { color: COLORS.ink, fontWeight: "800", fontSize: 13 },
  recordSub: { color: COLORS.muted, fontSize: 10, marginTop: 4 },
  statusPill: { fontSize: 9, fontWeight: "800", paddingHorizontal: 8, paddingVertical: 6, borderRadius: 10, overflow: "hidden", textTransform: "capitalize", maxWidth: 100 },
  symptoms: { color: "#59677c", fontSize: 11, lineHeight: 16, marginTop: 12, marginLeft: 48 },
  codeLine: { color: COLORS.blue, fontSize: 10, fontWeight: "700", marginTop: 8, marginLeft: 48 },
  documentBottom: { borderTopWidth: 1, borderColor: COLORS.border, marginTop: 13, paddingTop: 11, flexDirection: "row", alignItems: "center", justifyContent: "space-between" },
  amount: { color: COLORS.ink, fontSize: 14, fontWeight: "800" },
  emailButton: { borderRadius: 10, backgroundColor: COLORS.paleBlue, paddingHorizontal: 12, paddingVertical: 8 },
  emailButtonText: { color: COLORS.blue, fontSize: 11, fontWeight: "800" },
  loading: { paddingVertical: 45, alignItems: "center" },
  loadingText: { color: COLORS.muted, fontSize: 12, marginTop: 10 },
  empty: { alignItems: "center", backgroundColor: COLORS.white, borderRadius: 16, paddingHorizontal: 22, paddingVertical: 28, marginTop: 16, borderWidth: 1, borderColor: COLORS.border },
  emptyIcon: { fontSize: 24, color: COLORS.blue, marginBottom: 9 },
  emptyTitle: { color: COLORS.ink, fontSize: 14, fontWeight: "800" },
  emptyText: { color: COLORS.muted, fontSize: 11, lineHeight: 17, textAlign: "center", marginTop: 6 },
  errorCard: { backgroundColor: "#fff0ef", borderColor: "#f3d4d1", borderWidth: 1, padding: 13, borderRadius: 13, marginTop: 14 },
  errorTitle: { color: COLORS.red, fontSize: 12, fontWeight: "800" },
  errorText: { color: "#7d5553", fontSize: 11, lineHeight: 16, marginTop: 5 },
  retryButton: { alignSelf: "flex-start", paddingVertical: 7 },
  retryText: { color: COLORS.blue, fontWeight: "800", fontSize: 11 },
  footer: { paddingVertical: 24, alignItems: "center" },
  footerText: { color: "#9aa5b4", fontSize: 10 },
  modalSafe: { flex: 1, backgroundColor: COLORS.background },
  modalContainer: { flex: 1 },
  modalHeader: { paddingHorizontal: 20, paddingTop: 15, paddingBottom: 14, flexDirection: "row", alignItems: "center", justifyContent: "space-between", backgroundColor: COLORS.white, borderBottomWidth: 1, borderColor: COLORS.border },
  modalTitle: { color: COLORS.ink, fontSize: 21, fontWeight: "800" },
  closeButton: { width: 34, height: 34, borderRadius: 17, backgroundColor: COLORS.background, justifyContent: "center", alignItems: "center" },
  closeText: { color: COLORS.ink, fontSize: 25, lineHeight: 28 },
  formContent: { paddingHorizontal: 19, paddingTop: 20, paddingBottom: 35 },
  inputLabel: { color: COLORS.ink, fontSize: 10, fontWeight: "800", letterSpacing: 1, marginTop: 15, marginBottom: 8 },
  optional: { color: COLORS.muted, fontWeight: "500", letterSpacing: 0 },
  vehicleChoices: { flexDirection: "row", flexWrap: "wrap", gap: 7 },
  textInput: { minHeight: 46, borderRadius: 12, backgroundColor: COLORS.white, borderWidth: 1, borderColor: COLORS.border, paddingHorizontal: 12, color: COLORS.ink, fontSize: 13 },
  multiline: { minHeight: 100, paddingTop: 12 },
  formHint: { color: COLORS.muted, fontSize: 10, lineHeight: 15, marginTop: 6 },
  submitButton: { backgroundColor: COLORS.blue, minHeight: 48, borderRadius: 13, alignItems: "center", justifyContent: "center", marginTop: 23 },
  buttonDisabled: { opacity: 0.5 },
  inlineError: { backgroundColor: "#fff0ef", borderRadius: 11, padding: 11, marginBottom: 8 },
});
