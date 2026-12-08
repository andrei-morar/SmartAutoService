<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Client } from '@stomp/stompjs'
import ResourceManager from './components/ResourceManager.vue'
import LoginPanel from './components/LoginPanel.vue'
import { apiService, getAccessToken, getErrorMessage, setAccessToken } from './services/api'

const navigation = [
  { id: 'overview', label: 'Overview', icon: 'mdi-view-dashboard-outline' },
  { id: 'appointments', label: 'Appointments', icon: 'mdi-calendar-clock-outline' },
  { id: 'vehicles', label: 'Vehicles', icon: 'mdi-car-outline' },
  { id: 'parts-inventory', label: 'Parts catalog', icon: 'mdi-cog-outline' },
  { id: 'service-bays', label: 'Service bays', icon: 'mdi-warehouse' },
  { id: 'diagnostics', label: 'AI diagnostics', icon: 'mdi-brain' },
  { id: 'service-board', label: 'Service board', icon: 'mdi-view-kanban-outline' },
  { id: 'invoices', label: 'Invoices', icon: 'mdi-receipt-text-outline' },
]
const page = ref('overview')
const mobileNavigation = ref(false)
const vehicles = ref([])
const appointments = ref([])
const parts = ref([])
const bays = ref([])
const invoices = ref([])
const loading = ref(false)
const loadErrors = ref({})
const toast = ref({ show: false, message: '', color: 'success' })
const connected = ref(false)
const sessionReady = ref(false)
const currentUser = ref(null)
let stompClient

const labels = Object.fromEntries(navigation.map((item) => [item.id, item.label]))
const activeAppointments = computed(() => appointments.value.filter((item) => item.status !== 'COMPLETED'))
const appointmentsToday = computed(() => appointments.value.filter((item) => {
  const date = new Date(item.scheduledAt)
  return !Number.isNaN(date.getTime()) && date.toDateString() === new Date().toDateString()
}))
const availableBays = computed(() => bays.value.filter((item) => !item.occupied).length)
const lowStockParts = computed(() => parts.value.filter((item) => Number(item.stockQty) <= 5).length)
const appointmentOptions = computed(() => appointments.value.map((item) => ({
  ...item,
  label: `#${item.id} · ${vehicleLabel(vehicleForAppointment(item))} · ${formatDate(item.scheduledAt)}`,
})))
const vehicleOptions = computed(() => vehicles.value.map((item) => ({ ...item, label: vehicleLabel(item) })))
const bayOptions = computed(() => bays.value.map((item) => ({ ...item, label: item.bayCode || `Bay ${item.id}` })))

const vehicleColumns = [
  { title: 'Vehicle', key: 'model', format: (_, row) => `${row.year || ''} ${row.make || ''} ${row.model || ''}`.trim() },
  { title: 'Owner', key: 'ownerName' },
  { title: 'VIN', key: 'vin' },
  { title: 'Engine', key: 'engineCode' },
  { title: 'Mileage', key: 'mileage', format: (value) => value == null ? '—' : `${Number(value).toLocaleString()} km` },
  { title: 'Actions', key: 'actions', sortable: false, align: 'end' },
]
const appointmentColumns = [
  { title: 'Appointment', key: 'id', format: (value) => `#${value}` },
  { title: 'Vehicle', key: 'vehicleId', format: (_, row) => vehicleLabel(vehicleForAppointment(row)) },
  { title: 'Scheduled', key: 'scheduledAt', format: (value) => formatDate(value) },
  { title: 'Bay', key: 'bayId', format: (_, row) => bayForAppointment(row)?.bayCode || 'Unassigned' },
  { title: 'Status', key: 'status', chip: true },
  { title: 'Actions', key: 'actions', sortable: false, align: 'end' },
]
const partColumns = [
  { title: 'Part', key: 'name' },
  { title: 'Part number', key: 'partNumber' },
  { title: 'Brand', key: 'brand' },
  { title: 'In stock', key: 'stockQty' },
  { title: 'Unit price', key: 'unitPrice', format: (value) => money(value) },
  { title: 'Actions', key: 'actions', sortable: false, align: 'end' },
]
const bayColumns = [
  { title: 'Bay', key: 'bayCode' },
  { title: 'Specialization', key: 'specialization' },
  { title: 'Status', key: 'occupied', chip: true },
  { title: 'Actions', key: 'actions', sortable: false, align: 'end' },
]
const invoiceColumns = [
  { title: 'Invoice', key: 'id', format: (value) => `INV-${String(value).padStart(4, '0')}` },
  { title: 'Vehicle', key: 'appointmentId', format: (_, row) => vehicleLabel(vehicleForInvoice(row)) },
  { title: 'Issued', key: 'issuedAt', format: (value) => formatDate(value) },
  { title: 'Labor', key: 'laborCost', format: (value) => money(value) },
  { title: 'Parts', key: 'partsCost', format: (value) => money(value) },
  { title: 'Total', key: 'totalAmount', format: (value) => money(value) },
  { title: 'Payment', key: 'paymentStatus', chip: true },
]

const vehicleFields = computed(() => [
  { name: 'ownerId', label: 'Client owner ID', type: 'number', required: true, min: 1, hint: 'Create a CLIENT via POST /api/users first, then enter that user ID.' },
  { name: 'vin', label: 'VIN', required: true, maxlength: 17 },
  { name: 'make', label: 'Make', required: true },
  { name: 'model', label: 'Model', required: true },
  { name: 'year', label: 'Year', type: 'number', min: 1886, max: new Date().getFullYear() + 1, required: true },
  { name: 'engineCode', label: 'Engine code' },
  { name: 'mileage', label: 'Mileage (km)', type: 'number', min: 0, required: true },
])
const appointmentFields = computed(() => [
  { name: 'vehicleId', label: 'Vehicle', type: 'select', options: vehicleOptions.value, itemTitle: 'label', itemValue: 'id', required: true },
  { name: 'bayId', label: 'Service bay', type: 'select', options: [{ id: '', label: 'Unassigned' }, ...bayOptions.value], itemTitle: 'label', itemValue: 'id' },
  { name: 'scheduledAt', label: 'Scheduled date & time', type: 'datetime-local', required: true },
  { name: 'status', label: 'Status', type: 'select', options: ['PENDING', 'IN_DIAGNOSIS', 'IN_REPAIR', 'COMPLETED'].map((value) => ({ title: humanize(value), value })), required: true, default: 'PENDING' },
  { name: 'clientSymptoms', label: 'Client symptoms', type: 'textarea', required: true },
])
const partFields = [
  { name: 'partNumber', label: 'Part number', required: true },
  { name: 'name', label: 'Part name', required: true },
  { name: 'brand', label: 'Brand' },
  { name: 'stockQty', label: 'Stock quantity', type: 'number', min: 0, required: true },
  { name: 'unitPrice', label: 'Unit price', type: 'number', min: 0, required: true },
]
const bayFields = [
  { name: 'bayCode', label: 'Bay code', required: true },
  { name: 'specialization', label: 'Specialization' },
  { name: 'occupied', label: 'Currently occupied', type: 'checkbox' },
]

const appointmentSearch = ref('')
const appointmentStatusFilter = ref('ALL')
const appointmentDialog = ref(false)
const appointmentEditing = ref(null)
const appointmentSaving = ref(false)
const appointmentFormError = ref('')
const appointmentForm = ref({ vehicleId: null, bayId: '', scheduledAt: '', status: 'PENDING', clientSymptoms: '' })
const filteredAppointments = computed(() => {
  const query = appointmentSearch.value.trim().toLowerCase()
  return appointments.value.filter((item) => {
    const matchesStatus = appointmentStatusFilter.value === 'ALL' || item.status === appointmentStatusFilter.value
    const searchable = `${item.id} ${vehicleLabel(vehicleForAppointment(item))} ${item.clientSymptoms || ''} ${bayForAppointment(item)?.bayCode || ''}`.toLowerCase()
    return matchesStatus && (!query || searchable.includes(query))
  })
})
const invoiceSearch = ref('')
const filteredInvoices = computed(() => {
  const query = invoiceSearch.value.trim().toLowerCase()
  return invoices.value.filter((item) => `${item.id} ${vehicleLabel(vehicleForInvoice(item))} ${item.paymentStatus || ''}`.toLowerCase().includes(query))
})
const invoiceTotal = computed(() => invoices.value.reduce((sum, item) => sum + Number(item.totalAmount || 0), 0))
const nextAppointments = computed(() => [...appointments.value]
  .filter((item) => item.status !== 'COMPLETED')
  .sort((a, b) => new Date(a.scheduledAt) - new Date(b.scheduledAt))
  .slice(0, 5))

const selectedAppointmentId = ref(null)
const diagnosticSymptoms = ref('')
const obdCodes = ref('')
const diagnosticBusy = ref(false)
const diagnosticError = ref('')
const diagnosticReport = ref(null)
const diagnosticCommand = ref('')
const commandOutput = ref('')
const commandBusy = ref(false)
const assignPartId = ref(null)
const assignQuantity = ref(1)
const assigning = ref(false)
const reportId = computed(() => {
  const report = diagnosticReport.value
  return report?.id ?? report?.reportId ?? report?.diagnosticReportId ?? report?.report?.id ?? null
})
const suggestedParts = computed(() => structuredValue(
  diagnosticReport.value?.aiSuggestedParts ??
  diagnosticReport.value?.suggestedParts ??
  diagnosticReport.value?.report?.aiSuggestedParts,
))

watch(selectedAppointmentId, (id) => {
  const appointment = appointments.value.find((item) => String(item.id) === String(id))
  diagnosticSymptoms.value = appointment?.clientSymptoms || ''
  obdCodes.value = diagnosticReport.value?.rawObdCodes || ''
  diagnosticReport.value = null
  diagnosticError.value = ''
  commandOutput.value = ''
  assignPartId.value = null
})

const estimateDialog = ref(false)
const estimateAppointment = ref(null)
const laborHours = ref(1)
const laborRate = ref(95)
const estimatePartIds = ref([])
const estimateQuantities = ref({})
const finalizing = ref(false)
const estimateSubtotal = computed(() => estimatePartIds.value.reduce((sum, id) => {
  const part = parts.value.find((item) => String(item.id) === String(id))
  const quantity = Number(estimateQuantities.value[id] || 1)
  return sum + Number(part?.unitPrice || 0) * quantity
}, 0))
const estimateLabor = computed(() => Math.max(0, Number(laborHours.value || 0)) * Math.max(0, Number(laborRate.value || 0)))
const estimateTotal = computed(() => estimateLabor.value + estimateSubtotal.value)

function normalizeList(data) {
  if (Array.isArray(data)) return data
  if (Array.isArray(data?.content)) return data.content
  if (Array.isArray(data?.items)) return data.items
  if (Array.isArray(data?.data)) return data.data
  return []
}

async function loadResource(key, resource, target) {
  try {
    const data = await apiService.list(resource)
    target.value = normalizeList(data)
    delete loadErrors.value[key]
  } catch (error) {
    loadErrors.value[key] = getErrorMessage(error)
  }
}

async function refreshAll() {
  loading.value = true
  await Promise.all([
    loadResource('vehicles', 'vehicles', vehicles),
    loadResource('appointments', 'appointments', appointments),
    loadResource('parts-inventory', 'parts-inventory', parts),
    loadResource('service-bays', 'service-bays', bays),
    loadResource('invoices', 'invoices', invoices),
  ])
  loading.value = false
}

function refreshPage() {
  const endpoint = {
    appointments: ['appointments', appointments],
    vehicles: ['vehicles', vehicles],
    'parts-inventory': ['parts-inventory', parts],
    'service-bays': ['service-bays', bays],
    invoices: ['invoices', invoices],
  }[page.value]
  if (endpoint) loadResource(page.value, endpoint[0], endpoint[1])
  else refreshAll()
}

function goTo(id) {
  page.value = id
  mobileNavigation.value = false
  if (loadErrors.value[id]) refreshPage()
}

function vehicleLabel(vehicle) {
  if (!vehicle) return 'Vehicle details unavailable'
  return `${vehicle.year || ''} ${vehicle.make || ''} ${vehicle.model || ''}`.trim() || `Vehicle #${vehicle.id ?? '—'}`
}

function vehicleForAppointment(appointment) {
  if (!appointment) return null
  if (appointment.vehicle) return appointment.vehicle
  return vehicles.value.find((vehicle) => String(vehicle.id) === String(appointment.vehicleId)) || {
    id: appointment.vehicleId,
    make: appointment.vehicleMake,
    model: appointment.vehicleModel,
  }
}

function bayForAppointment(appointment) {
  if (!appointment) return null
  if (appointment.bay) return appointment.bay
  return bays.value.find((bay) => String(bay.id) === String(appointment.bayId))
}

function vehicleForInvoice(invoice) {
  if (invoice?.appointment?.vehicle) return invoice.appointment.vehicle
  const appointment = appointments.value.find((item) => String(item.id) === String(invoice?.appointmentId))
  return vehicleForAppointment(appointment)
}

function formatDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? String(value).replace('T', ' ')
    : date.toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' })
}

function money(value) {
  const amount = Number(value)
  return new Intl.NumberFormat(undefined, { style: 'currency', currency: 'USD' }).format(Number.isFinite(amount) ? amount : 0)
}

function humanize(value) {
  return String(value || '').toLowerCase().replace(/_/g, ' ').replace(/\b\w/g, (letter) => letter.toUpperCase())
}

function structuredValue(value) {
  if (value == null || value === '') return ''
  if (typeof value === 'string') {
    try {
      const parsed = JSON.parse(value)
      return Array.isArray(parsed) ? parsed.join('\n') : typeof parsed === 'object' ? JSON.stringify(parsed, null, 2) : String(parsed)
    } catch {
      return value
    }
  }
  if (Array.isArray(value)) return value.map((item) => typeof item === 'object' ? JSON.stringify(item) : item).join('\n')
  return JSON.stringify(value, null, 2)
}

function reportSection(...keys) {
  const report = diagnosticReport.value?.report || diagnosticReport.value
  const key = keys.find((candidate) => report?.[candidate] != null && report[candidate] !== '')
  return key ? structuredValue(report[key]) : ''
}

function reportObject(result) {
  if (result?.report && typeof result.report === 'object') return { ...result, ...result.report, report: result.report }
  return result && typeof result === 'object' ? result : { message: String(result ?? 'Analysis complete.') }
}

async function runAnalysis() {
  if (!selectedAppointmentId.value) {
    diagnosticError.value = 'Select an appointment before running a diagnosis.'
    return
  }
  diagnosticBusy.value = true
  diagnosticError.value = ''
  commandOutput.value = ''
  try {
    const result = await apiService.analyze(selectedAppointmentId.value, {
      symptoms: diagnosticSymptoms.value,
      rawObdCodes: obdCodes.value,
    })
    diagnosticReport.value = reportObject(result)
    if (diagnosticReport.value.rawObdCodes == null) diagnosticReport.value.rawObdCodes = obdCodes.value
    if (!reportId.value) {
      diagnosticError.value = 'Analysis completed, but the response did not include a diagnostic report ID. Part assignment and commands require that ID.'
    }
  } catch (error) {
    diagnosticError.value = getErrorMessage(error)
  } finally {
    diagnosticBusy.value = false
  }
}

async function runCommand(command = diagnosticCommand.value) {
  const normalized = command.trim()
  if (!normalized) return
  if (!reportId.value) {
    diagnosticError.value = 'Run an AI diagnosis first to create a report for this command.'
    return
  }
  commandBusy.value = true
  diagnosticError.value = ''
  try {
    const result = await apiService.command(normalized, reportId.value)
    if (result?.summary) {
      commandOutput.value = result.summary
    } else if (result?.usage) {
      const usage = result.usage
      commandOutput.value = [
        `AI diagnoses: ${usage.diagnosisCount ?? 0}`,
        `Average latency: ${(Number(usage.averageLatencyMillis ?? 0) / 1000).toFixed(1)} s`,
        `Tokens consumed: ${usage.totalTokensConsumed ?? 0}`,
      ].join('\n')
    } else {
      commandOutput.value = structuredValue(result?.result ?? result?.response ?? result?.message ?? result)
    }
    diagnosticCommand.value = normalized
  } catch (error) {
    diagnosticError.value = getErrorMessage(error)
  } finally {
    commandBusy.value = false
  }
}

async function assignSuggestedPart() {
  if (!reportId.value || !assignPartId.value) {
    diagnosticError.value = 'Choose a part and make sure a diagnostic report is available.'
    return
  }
  assigning.value = true
  diagnosticError.value = ''
  try {
    await apiService.assignPart(reportId.value, Number(assignPartId.value), Math.max(1, Number(assignQuantity.value) || 1))
    showToast('Suggested part assigned to the work order.')
    await loadResource('parts-inventory', 'parts-inventory', parts)
  } catch (error) {
    diagnosticError.value = getErrorMessage(error)
  } finally {
    assigning.value = false
  }
}

function openEstimate(appointment) {
  estimateAppointment.value = {
    ...appointment,
    vehicle: vehicleForAppointment(appointment),
    bay: bayForAppointment(appointment),
  }
  laborHours.value = 1
  laborRate.value = 95
  estimatePartIds.value = []
  estimateQuantities.value = {}
  estimateDialog.value = true
}

function openAppointmentForm(appointment = null) {
  appointmentEditing.value = appointment
  appointmentFormError.value = ''
  appointmentForm.value = appointment
    ? {
        vehicleId: appointment.vehicleId ?? appointment.vehicle?.id ?? null,
        bayId: appointment.bayId ?? appointment.bay?.id ?? '',
        scheduledAt: String(appointment.scheduledAt || '').slice(0, 16),
        status: appointment.status || 'PENDING',
        clientSymptoms: appointment.clientSymptoms || '',
      }
    : { vehicleId: null, bayId: '', scheduledAt: '', status: 'PENDING', clientSymptoms: '' }
  appointmentDialog.value = true
}

async function saveAppointment() {
  if (!appointmentForm.value.vehicleId || !appointmentForm.value.scheduledAt || !appointmentForm.value.clientSymptoms.trim()) {
    appointmentFormError.value = 'Select a vehicle, schedule a date, and enter the client symptoms.'
    return
  }
  appointmentSaving.value = true
  appointmentFormError.value = ''
  const payload = {
    vehicleId: Number(appointmentForm.value.vehicleId),
    bayId: appointmentForm.value.bayId ? Number(appointmentForm.value.bayId) : null,
    scheduledAt: appointmentForm.value.scheduledAt,
    status: appointmentForm.value.status,
    clientSymptoms: appointmentForm.value.clientSymptoms.trim(),
  }
  try {
    if (appointmentEditing.value?.id != null) {
      await apiService.update('appointments', appointmentEditing.value.id, payload)
      showToast('Appointment updated.')
    } else {
      await apiService.create('appointments', payload)
      showToast('Appointment created.')
    }
    appointmentDialog.value = false
    await refreshAll()
  } catch (error) {
    appointmentFormError.value = getErrorMessage(error)
  } finally {
    appointmentSaving.value = false
  }
}

async function deleteAppointment(appointment) {
  if (!window.confirm(`Delete appointment #${appointment.id}? This action cannot be undone.`)) return
  try {
    await apiService.remove('appointments', appointment.id)
    showToast('Appointment deleted.')
    await refreshAll()
  } catch (error) {
    showToast(getErrorMessage(error), 'error')
  }
}

function showToast(message, color = 'success') {
  toast.value = { show: true, message, color }
}

async function finalizeAppointment() {
  if (!estimateAppointment.value?.id) return
  finalizing.value = true
  try {
    const partsToAssign = estimatePartIds.value.map((id) => ({
      partId: Number(id),
      quantity: Math.max(1, Number(estimateQuantities.value[id]) || 1),
    }))
    await apiService.finalize(estimateAppointment.value.id, {
      laborCost: estimateLabor.value,
      parts: partsToAssign,
    })
    estimateDialog.value = false
    showToast('Work order finalized. Invoice records have been refreshed.')
    await refreshAll()
  } catch (error) {
    showToast(getErrorMessage(error), 'error')
  } finally {
    finalizing.value = false
  }
}

function displayAppointment(item) {
  return item?.appointment || item
}

function boardAppointments(status) {
  return appointments.value.filter((item) => item.status === status)
}

function handleSocketMessage(message) {
  try {
    const event = JSON.parse(message.body)
    const appointment = event?.appointment || event?.data?.appointment || event?.data || event
    if (Array.isArray(event?.appointments)) {
      appointments.value = event.appointments
      return
    }
    if (appointment && appointment.id != null) {
      const index = appointments.value.findIndex((item) => String(item.id) === String(appointment.id))
      if (index >= 0) appointments.value.splice(index, 1, { ...appointments.value[index], ...appointment })
      else appointments.value.unshift(appointment)
      return
    }
  } catch {
    // Unknown event payload: refresh below to keep the live board consistent.
  }
  loadResource('appointments', 'appointments', appointments)
}

function connectSocket() {
  if (stompClient?.active) void stompClient.deactivate()
  const brokerURL = import.meta.env.VITE_WS_URL || 'ws://localhost:8080/ws-service'
  stompClient = new Client({
    brokerURL,
    connectHeaders: { Authorization: `Bearer ${getAccessToken()}` },
    reconnectDelay: 5000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    onConnect: () => {
      connected.value = true
      stompClient.subscribe('/topic/appointments', handleSocketMessage)
    },
    onDisconnect: () => { connected.value = false },
    onWebSocketClose: () => { connected.value = false },
    onStompError: () => { connected.value = false },
  })
  stompClient.activate()
}

function handleAuthenticated(response) {
  sessionStorage.setItem('accessToken', response.accessToken)
  setAccessToken(response.accessToken)
  currentUser.value = response.user
  void refreshAll()
  connectSocket()
}

function signOut() {
  if (stompClient?.active) void stompClient.deactivate()
  sessionStorage.removeItem('accessToken')
  setAccessToken(null)
  currentUser.value = null
  connected.value = false
  vehicles.value = []
  appointments.value = []
  parts.value = []
  bays.value = []
  invoices.value = []
  loadErrors.value = {}
}

onMounted(async () => {
  const token = getAccessToken()
  if (token) {
    setAccessToken(token)
    try {
      const user = await apiService.me()
      if (['ADMIN', 'MECHANIC'].includes(user.role)) {
        currentUser.value = user
      } else {
        signOut()
      }
    } catch {
      signOut()
    }
  }
  sessionReady.value = true
  if (currentUser.value) {
    await refreshAll()
    connectSocket()
  }
})
onBeforeUnmount(() => {
  if (stompClient?.active) stompClient.deactivate()
})
</script>

<template>
  <v-app>
  <LoginPanel v-if="sessionReady && !currentUser" @authenticated="handleAuthenticated" />
  <main v-else-if="!sessionReady" class="auth-loading"><v-progress-circular indeterminate color="accent" /></main>
  <div v-else class="app-shell">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-mark"><v-icon icon="mdi-wrench-clock" size="21" /></div>
        <div><div class="brand-title">WorkshopOS</div><div class="brand-caption">Smart Auto Service</div></div>
      </div>
      <div class="nav-label">WORKSPACE</div>
      <nav class="nav-list" aria-label="Main navigation">
        <v-btn
          v-for="item in navigation"
          :key="item.id"
          variant="text"
          class="nav-item"
          :class="{ active: page === item.id }"
          @click="goTo(item.id)"
        >
          <v-icon :icon="item.icon" size="19" />
          <span>{{ item.label }}</span>
          <span v-if="item.id === 'appointments' && activeAppointments.length" class="nav-count">{{ activeAppointments.length }}</span>
        </v-btn>
      </nav>
      <div class="sidebar-footer">
        <div class="connection-line"><span class="connection-dot" :class="{ connected }" />{{ connected ? 'Live updates connected' : 'Reconnecting live updates' }}</div>
        <div class="side-footnote">Workshop management console</div>
      </div>
    </aside>

    <v-navigation-drawer v-model="mobileNavigation" temporary class="mobile-drawer">
      <div class="brand">
        <div class="brand-mark"><v-icon icon="mdi-wrench-clock" size="21" /></div>
        <div><div class="brand-title">WorkshopOS</div><div class="brand-caption">Smart Auto Service</div></div>
      </div>
      <div class="nav-label">WORKSPACE</div>
      <nav class="nav-list">
        <v-btn v-for="item in navigation" :key="item.id" variant="text" class="nav-item" :class="{ active: page === item.id }" @click="goTo(item.id)">
          <v-icon :icon="item.icon" size="19" /><span>{{ item.label }}</span>
        </v-btn>
      </nav>
    </v-navigation-drawer>

    <div class="main-area">
      <header class="topbar">
        <div class="breadcrumb">
          <v-btn class="mobile-menu" icon="mdi-menu" size="small" variant="text" aria-label="Open menu" @click="mobileNavigation = true" />
          <span>Workspace</span><v-icon icon="mdi-chevron-right" size="15" /><strong>{{ labels[page] }}</strong>
        </div>
        <div class="topbar-actions">
          <span class="today-label">{{ new Date().toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' }) }}</span>
          <v-btn icon="mdi-refresh" size="small" variant="text" aria-label="Refresh data" :loading="loading" @click="refreshAll" />
          <span class="today-label">{{ currentUser?.fullName }}</span>
          <v-btn icon="mdi-logout" size="small" variant="text" aria-label="Sign out" @click="signOut" />
        </div>
      </header>

      <main class="content">
        <v-alert v-if="loadErrors[page] && page !== 'appointments'" type="error" variant="tonal" closable class="mb-5">
          {{ loadErrors[page] }}
          <template #append><v-btn size="small" variant="text" @click="refreshPage">Retry</v-btn></template>
        </v-alert>

        <section v-if="page === 'overview'" class="page-section">
          <header class="page-heading">
            <div><p class="eyebrow">YOUR WORKSHOP AT A GLANCE</p><h1>Good {{ new Date().getHours() < 12 ? 'morning' : new Date().getHours() < 18 ? 'afternoon' : 'evening' }}</h1><p class="muted">Here’s what’s happening across your service center today.</p></div>
            <v-btn color="accent" prepend-icon="mdi-plus" rounded="lg" @click="goTo('appointments')">Manage appointments</v-btn>
          </header>
          <div class="metric-grid">
            <v-card class="metric-card" elevation="0" rounded="xl"><div class="metric-top"><span>Today’s appointments</span><span class="metric-icon"><v-icon icon="mdi-calendar-check-outline" size="17" /></span></div><div class="metric-number">{{ appointmentsToday.length }}</div><div class="metric-note">Scheduled for today</div></v-card>
            <v-card class="metric-card" elevation="0" rounded="xl"><div class="metric-top"><span>Active work orders</span><span class="metric-icon"><v-icon icon="mdi-clipboard-text-clock-outline" size="17" /></span></div><div class="metric-number">{{ activeAppointments.length }}</div><div class="metric-note">Across all service stages</div></v-card>
            <v-card class="metric-card" elevation="0" rounded="xl"><div class="metric-top"><span>Available bays</span><span class="metric-icon"><v-icon icon="mdi-warehouse" size="17" /></span></div><div class="metric-number">{{ availableBays }}<small class="metric-note"> / {{ bays.length }}</small></div><div class="metric-note">Ready to receive vehicles</div></v-card>
            <v-card class="metric-card" elevation="0" rounded="xl"><div class="metric-top"><span>Invoice revenue</span><span class="metric-icon"><v-icon icon="mdi-cash-multiple" size="17" /></span></div><div class="metric-number">{{ money(invoiceTotal) }}</div><div class="metric-note">{{ invoices.length }} invoices on record</div></v-card>
          </div>
          <div class="dashboard-grid">
            <v-card class="panel-card dashboard-panel" elevation="0" rounded="xl">
              <div class="section-title">Upcoming appointments <span class="count-pill">{{ nextAppointments.length }}</span></div>
              <div v-if="nextAppointments.length">
                <div v-for="appointment in nextAppointments" :key="appointment.id" class="appointment-row">
                  <div class="appointment-date">{{ new Date(appointment.scheduledAt).toLocaleDateString(undefined, { month: 'short', day: 'numeric' }) }}</div>
                  <div class="row-main">                  <div class="row-title">{{ vehicleLabel(vehicleForAppointment(appointment)) }}</div><div class="row-subtitle">{{ formatDate(appointment.scheduledAt) }} · {{ bayForAppointment(appointment)?.bayCode || 'Bay unassigned' }}</div></div>
                  <span class="status-chip" :class="String(appointment.status).toLowerCase()">{{ humanize(appointment.status) }}</span>
                </div>
              </div>
              <div v-else class="empty-state">No upcoming appointments. Your schedule is clear.</div>
              <v-btn variant="text" color="accent" class="mt-2" append-icon="mdi-arrow-right" @click="goTo('appointments')">View all appointments</v-btn>
            </v-card>
            <v-card class="panel-card dashboard-panel" elevation="0" rounded="xl">
              <div class="section-title">Parts inventory</div>
              <div class="metric-number">{{ parts.length }}</div>
              <div class="muted">Cataloged parts available</div>
              <v-divider class="my-5" />
              <div class="metric-top"><span>Low stock items</span><span :class="lowStockParts ? 'text-warning' : 'text-success'">{{ lowStockParts }} parts</span></div>
              <div class="muted mt-2">Items with 5 or fewer units remaining</div>
              <v-btn variant="text" color="accent" class="mt-5" append-icon="mdi-arrow-right" @click="goTo('parts-inventory')">Open parts catalog</v-btn>
            </v-card>
          </div>
        </section>

        <ResourceManager
          v-else-if="page === 'vehicles'"
          title="Vehicles"
          singular="vehicle"
          description="Manage customer vehicles and their service history."
          resource="vehicles"
          :rows="vehicles"
          :columns="vehicleColumns"
          :fields="vehicleFields"
          :search-keys="['make', 'model', 'vin', 'engineCode']"
          @refresh="refreshAll"
        />
        <section v-if="page === 'appointments'" class="page-section appointment-view">
          <header class="page-heading">
            <div><p class="eyebrow">SERVICE SCHEDULING</p><h1>Appointments</h1><p class="muted">Filter the schedule, open a diagnosis, or prepare an estimate.</p></div>
            <v-btn color="accent" prepend-icon="mdi-plus" rounded="lg" @click="openAppointmentForm()">New appointment</v-btn>
          </header>
          <v-alert v-if="loadErrors.appointments" type="error" variant="tonal" closable>{{ loadErrors.appointments }} <v-btn size="small" variant="text" @click="refreshPage">Retry</v-btn></v-alert>
          <v-card class="panel-card" rounded="xl" elevation="0">
            <div class="table-toolbar">
              <div class="section-title">Appointments <span class="count-pill">{{ filteredAppointments.length }}</span></div>
              <div class="filter-row">
                <v-select v-model="appointmentStatusFilter" :items="[{ title: 'All statuses', value: 'ALL' }, ...['PENDING', 'IN_DIAGNOSIS', 'IN_REPAIR', 'COMPLETED'].map((value) => ({ title: humanize(value), value }))]" density="compact" variant="outlined" hide-details max-width="170" />
                <v-text-field v-model="appointmentSearch" density="compact" variant="outlined" prepend-inner-icon="mdi-magnify" placeholder="Search schedule" hide-details clearable max-width="240" />
              </div>
            </div>
            <v-data-table :headers="appointmentColumns" :items="filteredAppointments" :items-per-page="8" class="data-table">
              <template #item.vehicleId="{ item }">{{ vehicleLabel(vehicleForAppointment(item)) }}</template>
              <template #item.scheduledAt="{ item }">{{ formatDate(item.scheduledAt) }}</template>
              <template #item.bayId="{ item }">{{ bayForAppointment(item)?.bayCode || 'Unassigned' }}</template>
              <template #item.status="{ item }"><span class="status-chip" :class="String(item.status).toLowerCase()">{{ humanize(item.status) }}</span></template>
              <template #item.actions="{ item }">
                <div class="table-actions">
                  <v-tooltip text="Edit appointment"><template #activator="{ props }"><v-btn v-bind="props" icon="mdi-pencil-outline" size="small" variant="text" aria-label="Edit appointment" @click="openAppointmentForm(item)" /></template></v-tooltip>
                  <v-tooltip text="AI diagnosis"><template #activator="{ props }"><v-btn v-bind="props" icon="mdi-brain" size="small" variant="text" aria-label="Run AI diagnosis" @click="selectedAppointmentId = item.id; goTo('diagnostics')" /></template></v-tooltip>
                  <v-tooltip text="Estimate & finalize"><template #activator="{ props }"><v-btn v-bind="props" icon="mdi-receipt-text-outline" size="small" variant="text" aria-label="Create estimate" @click="openEstimate(item)" /></template></v-tooltip>
                  <v-tooltip text="Delete appointment"><template #activator="{ props }"><v-btn v-bind="props" icon="mdi-delete-outline" size="small" variant="text" color="error" aria-label="Delete appointment" @click="deleteAppointment(item)" /></template></v-tooltip>
                </div>
              </template>
              <template #no-data><div class="empty-state">No appointments match these filters.</div></template>
            </v-data-table>
          </v-card>
        </section>

        <ResourceManager
          v-else-if="page === 'parts-inventory'"
          title="Parts catalog"
          singular="part"
          description="Maintain part numbers, stock quantities, brands, and unit pricing."
          resource="parts-inventory"
          :rows="parts"
          :columns="partColumns"
          :fields="partFields"
          :search-keys="['name', 'partNumber', 'brand']"
          @refresh="refreshAll"
        />
        <ResourceManager
          v-else-if="page === 'service-bays'"
          title="Service bays"
          singular="service bay"
          description="Manage workshop capacity and bay specializations."
          resource="service-bays"
          :rows="bays"
          :columns="bayColumns"
          :fields="bayFields"
          :search-keys="['bayCode', 'specialization']"
          @refresh="refreshAll"
        />

        <section v-else-if="page === 'diagnostics'" class="page-section">
          <header class="page-heading">
            <div><p class="eyebrow">AI-ASSISTED SERVICE</p><h1>Diagnostic console</h1><p class="muted">Combine customer-reported symptoms with OBD-II codes for a structured diagnostic report.</p></div>
            <v-chip :color="connected ? 'success' : 'warning'" variant="tonal" :prepend-icon="connected ? 'mdi-access-point' : 'mdi-access-point-off'">{{ connected ? 'Live service connected' : 'Live service offline' }}</v-chip>
          </header>
          <v-alert v-if="loadErrors.appointments" type="warning" variant="tonal">{{ loadErrors.appointments }} <v-btn size="small" variant="text" @click="refreshPage">Retry</v-btn></v-alert>
          <div class="diagnostic-grid">
            <v-card class="panel-card diagnostic-panel" elevation="0" rounded="xl">
              <div class="section-title mb-5">Vehicle intake</div>
              <v-select v-model="selectedAppointmentId" :items="appointmentOptions" item-title="label" item-value="id" label="Select appointment" variant="outlined" density="comfortable" />
              <v-textarea v-model="diagnosticSymptoms" label="Customer-reported symptoms" placeholder="Describe sounds, warning lights, handling issues, or when the issue occurs" variant="outlined" rows="4" />
              <v-textarea v-model="obdCodes" label="OBD-II codes" placeholder="e.g. P0301, P0420" hint="Separate multiple codes with commas, spaces, or new lines." persistent-hint variant="outlined" rows="2" />
              <v-alert v-if="diagnosticError" type="error" variant="tonal" class="inline-alert" closable @click:close="diagnosticError = ''">{{ diagnosticError }}</v-alert>
              <v-btn color="accent" block class="mt-5" prepend-icon="mdi-auto-fix" :loading="diagnosticBusy" :disabled="!selectedAppointmentId" @click="runAnalysis">Analyze with AI</v-btn>
            </v-card>
            <v-card class="panel-card diagnostic-panel diagnostic-output" elevation="0" rounded="xl">
              <div class="section-title">Diagnostic report</div>
              <div v-if="diagnosticReport">
                <div class="report-meta muted mt-1">Report {{ reportId ? `#${reportId}` : 'received' }} <span v-if="diagnosticReport.createdAt">· {{ formatDate(diagnosticReport.createdAt) }}</span></div>
                <div v-if="reportSection('aiProbableCauses', 'probableCauses', 'causes')" class="output-block">
                  <div class="output-label">Probable causes</div><div class="output-text">{{ reportSection('aiProbableCauses', 'probableCauses', 'causes') }}</div>
                </div>
                <div v-if="reportSection('aiRecommendedChecks', 'recommendedChecks', 'checks')" class="output-block">
                  <div class="output-label">Recommended checks</div><div class="output-text">{{ reportSection('aiRecommendedChecks', 'recommendedChecks', 'checks') }}</div>
                </div>
                <div v-if="suggestedParts" class="output-block">
                  <div class="output-label">Suggested parts</div><div class="output-text">{{ suggestedParts }}</div>
                  <div v-if="reportId && parts.length" class="assign-row mt-3">
                    <v-select v-model="assignPartId" :items="parts" item-title="name" item-value="id" label="Assign a catalog part" variant="outlined" density="compact" hide-details />
                    <v-text-field v-model.number="assignQuantity" type="number" label="Qty" min="1" variant="outlined" density="compact" hide-details max-width="85" />
                    <v-btn color="accent" icon="mdi-plus" aria-label="Assign part" :loading="assigning" @click="assignSuggestedPart" />
                  </div>
                </div>
                <div v-if="diagnosticReport.mechanicVerifiedNotes" class="output-block">
                  <div class="output-label">Mechanic notes</div><div class="output-text">{{ structuredValue(diagnosticReport.mechanicVerifiedNotes) }}</div>
                </div>
                <div v-if="!reportSection('aiProbableCauses', 'probableCauses', 'causes') && !reportSection('aiRecommendedChecks', 'recommendedChecks', 'checks') && !suggestedParts" class="output-block">
                  <div class="output-label">Analysis response</div><div class="output-text">{{ structuredValue(diagnosticReport.message || diagnosticReport) }}</div>
                </div>
                <div class="command-box">
                  <v-text-field v-model="diagnosticCommand" placeholder="/summary or /usage" density="compact" variant="outlined" hide-details @keyup.enter="runCommand()" />
                  <v-btn variant="tonal" color="accent" :loading="commandBusy" :disabled="!reportId" @click="runCommand()">Run</v-btn>
                </div>
                <div class="command-help">Commands: <button class="text-command" @click="diagnosticCommand = '/summary'; runCommand('/summary')">/summary</button> · <button class="text-command" @click="diagnosticCommand = '/usage'; runCommand('/usage')">/usage</button></div>
                <div v-if="commandOutput" class="output-block"><div class="output-label">Command response</div><div class="output-text">{{ commandOutput }}</div></div>
              </div>
              <div v-else class="empty-state"><v-icon icon="mdi-text-box-search-outline" size="34" /><p>Choose an appointment and run an analysis to see structured results here.</p></div>
            </v-card>
          </div>
        </section>

        <section v-else-if="page === 'service-board'" class="page-section">
          <header class="page-heading">
            <div><p class="eyebrow">LIVE WORKSHOP FLOOR</p><h1>Service board</h1><p class="muted">Appointments update live as work moves through each service stage.</p></div>
            <div class="connection-line"><span class="connection-dot" :class="{ connected }" />{{ connected ? 'Connected to live board' : 'Reconnecting…' }}</div>
          </header>
          <v-alert v-if="loadErrors.appointments" type="error" variant="tonal" closable>{{ loadErrors.appointments }} <v-btn size="small" variant="text" @click="refreshPage">Retry</v-btn></v-alert>
          <div class="service-board">
            <div v-for="lane in [{ value: 'PENDING', title: 'Scheduled' }, { value: 'IN_DIAGNOSIS', title: 'In diagnosis' }, { value: 'IN_REPAIR', title: 'In repair' }, { value: 'COMPLETED', title: 'Completed' }]" :key="lane.value" class="board-column">
              <div class="board-column-head">{{ lane.title }} <span>{{ boardAppointments(lane.value).length }}</span></div>
              <article v-for="appointment in boardAppointments(lane.value)" :key="appointment.id" class="board-card">
                <div class="board-card-title">{{ vehicleLabel(vehicleForAppointment(appointment)) }}</div>
                <div class="row-subtitle">Work order #{{ appointment.id }}</div>
                <div class="board-card-meta"><span>{{ formatDate(appointment.scheduledAt) }}</span><span>·</span><span>{{ bayForAppointment(appointment)?.bayCode || 'No bay' }}</span></div>
                <div v-if="appointment.clientSymptoms" class="board-card-meta">{{ appointment.clientSymptoms }}</div>
              </article>
              <div v-if="!boardAppointments(lane.value).length" class="empty-state">No work orders</div>
            </div>
          </div>
        </section>

        <section v-else-if="page === 'invoices'" class="page-section">
          <header class="page-heading">
            <div><p class="eyebrow">BILLING & CLIENT RECORDS</p><h1>Invoices</h1><p class="muted">Review finalized service work, labor and parts breakdowns, and payment status.</p></div>
            <div class="invoice-total">{{ money(invoiceTotal) }} total</div>
          </header>
          <v-card class="panel-card" rounded="xl" elevation="0">
            <div class="table-toolbar">
              <div class="section-title">Invoice history <span class="count-pill">{{ filteredInvoices.length }}</span></div>
              <v-text-field v-model="invoiceSearch" density="compact" variant="outlined" prepend-inner-icon="mdi-magnify" placeholder="Search invoices" hide-details clearable max-width="260" />
            </div>
            <v-data-table :headers="invoiceColumns" :items="filteredInvoices" :items-per-page="8" class="data-table">
              <template #item.appointmentId="{ item }">{{ vehicleLabel(vehicleForInvoice(item)) }}</template>
              <template #item.issuedAt="{ item }">{{ formatDate(item.issuedAt) }}</template>
              <template #item.laborCost="{ item }">{{ money(item.laborCost) }}</template>
              <template #item.partsCost="{ item }">{{ money(item.partsCost) }}</template>
              <template #item.totalAmount="{ item }"><strong class="invoice-total">{{ money(item.totalAmount) }}</strong></template>
              <template #item.paymentStatus="{ item }"><span class="status-chip" :class="String(item.paymentStatus).toLowerCase()">{{ humanize(item.paymentStatus) }}</span></template>
              <template #no-data><div class="empty-state">No invoices found. Finalized work orders will appear here.</div></template>
            </v-data-table>
          </v-card>
        </section>
      </main>
    </div>

    <v-dialog v-model="appointmentDialog" max-width="620">
      <v-card rounded="xl" class="editor-card">
        <v-card-title class="dialog-title">{{ appointmentEditing ? 'Edit appointment' : 'New appointment' }}</v-card-title>
        <v-card-text>
          <v-alert v-if="appointmentFormError" type="error" variant="tonal" class="mb-4">{{ appointmentFormError }}</v-alert>
          <v-select v-model="appointmentForm.vehicleId" :items="vehicleOptions" item-title="label" item-value="id" label="Vehicle" variant="outlined" required />
          <div class="form-grid">
            <v-text-field v-model="appointmentForm.scheduledAt" label="Scheduled date & time" type="datetime-local" variant="outlined" required />
            <v-select v-model="appointmentForm.bayId" :items="[{ id: '', label: 'Unassigned' }, ...bayOptions]" item-title="label" item-value="id" label="Service bay" variant="outlined" />
            <v-select v-model="appointmentForm.status" :items="['PENDING', 'IN_DIAGNOSIS', 'IN_REPAIR', 'COMPLETED'].map((value) => ({ title: humanize(value), value }))" label="Status" variant="outlined" />
            <v-textarea v-model="appointmentForm.clientSymptoms" label="Client symptoms" placeholder="Describe the reported issue" variant="outlined" rows="3" class="form-wide" required />
          </div>
        </v-card-text>
        <v-card-actions class="dialog-actions"><v-spacer /><v-btn variant="text" @click="appointmentDialog = false">Cancel</v-btn><v-btn color="accent" :loading="appointmentSaving" @click="saveAppointment">{{ appointmentEditing ? 'Save changes' : 'Create appointment' }}</v-btn></v-card-actions>
      </v-card>
    </v-dialog>

    <v-dialog v-model="estimateDialog" max-width="690" scrollable>
      <v-card rounded="xl" class="editor-card">
        <v-card-title class="dialog-title">Service estimate & invoice</v-card-title>
        <v-card-text v-if="estimateAppointment">
          <div class="client-summary">
            <strong>Client service summary</strong><br />
            Vehicle: {{ vehicleLabel(estimateAppointment.vehicle) }} · VIN {{ estimateAppointment.vehicle?.vin || 'not recorded' }}<br />
            Appointment #{{ estimateAppointment.id }} · {{ formatDate(estimateAppointment.scheduledAt) }}<br />
            Concern: {{ estimateAppointment.clientSymptoms || 'No symptoms recorded' }}
          </div>
          <div class="form-grid">
            <v-text-field v-model.number="laborHours" label="Estimated labor hours" type="number" min="0" step="0.25" variant="outlined" />
            <v-text-field v-model.number="laborRate" label="Labor rate / hour (USD)" type="number" min="0" step="1" variant="outlined" />
          </div>
          <div class="section-title mb-2">Parts and quantities</div>
          <div v-if="parts.length" class="estimate-parts">
            <div v-for="part in parts" :key="part.id" class="estimate-part-row">
              <v-checkbox v-model="estimatePartIds" :value="part.id" :label="`${part.name} · ${money(part.unitPrice)} each · ${part.stockQty} in stock`" density="compact" hide-details />
              <v-text-field v-if="estimatePartIds.includes(part.id)" v-model.number="estimateQuantities[part.id]" type="number" min="1" :max="part.stockQty" label="Qty" density="compact" variant="outlined" hide-details max-width="85" />
            </div>
          </div>
          <div v-else class="muted mb-4">No parts are cataloged yet.</div>
          <div class="estimate-summary mt-4">
            <div class="estimate-line"><span>Labor · {{ Number(laborHours || 0) }} hrs × {{ money(laborRate) }}</span><span>{{ money(estimateLabor) }}</span></div>
            <div class="estimate-line"><span>Parts subtotal</span><span>{{ money(estimateSubtotal) }}</span></div>
            <div class="estimate-line total"><span>Estimated total</span><span>{{ money(estimateTotal) }}</span></div>
          </div>
          <v-alert type="info" variant="tonal" density="compact" class="mt-4">Finalization saves the labor estimate, assigns selected parts to the work order, and creates the invoice.</v-alert>
        </v-card-text>
        <v-card-actions class="dialog-actions">
          <v-spacer />
          <v-btn variant="text" @click="estimateDialog = false">Cancel</v-btn>
          <v-btn color="accent" prepend-icon="mdi-check-circle-outline" :loading="finalizing" @click="finalizeAppointment">Finalize work order</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
    <v-snackbar v-model="toast.show" :color="toast.color" timeout="4000">{{ toast.message }}</v-snackbar>
  </div>
  </v-app>
</template>
