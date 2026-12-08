<script setup>
import { computed, ref, watch } from 'vue'
import { apiService, getErrorMessage } from '../services/api'

const props = defineProps({
  title: { type: String, required: true },
  singular: { type: String, default: '' },
  description: { type: String, default: '' },
  resource: { type: String, required: true },
  rows: { type: Array, default: () => [] },
  columns: { type: Array, required: true },
  fields: { type: Array, required: true },
  searchKeys: { type: Array, default: () => [] },
})
const emit = defineEmits(['refresh'])
const search = ref('')
const dialog = ref(false)
const deleting = ref(null)
const saving = ref(false)
const error = ref('')
const editing = ref(null)
const form = ref({})
const vinConsent = ref(false)
const vinDecoding = ref(false)
const vinDecodeError = ref('')
const vinDecodeInfo = ref('')

const filteredRows = computed(() => {
  const needle = search.value.trim().toLowerCase()
  if (!needle) return props.rows
  return props.rows.filter((row) =>
    props.searchKeys.some((key) => String(key.split('.').reduce((value, part) => value?.[part], row) ?? '').toLowerCase().includes(needle)),
  )
})
const singularTitle = computed(() => props.singular || props.title.replace(/s$/, ''))

function readPath(object, path) {
  return path.split('.').reduce((value, part) => value?.[part], object)
}

function display(value, column) {
  const item = readPath(value, column.key)
  if (column.format) return column.format(item, value)
  if (item === true) return 'Occupied'
  if (item === false) return 'Available'
  return item ?? '—'
}

function openEditor(row = null) {
  editing.value = row
  vinConsent.value = false
  vinDecoding.value = false
  vinDecodeError.value = ''
  vinDecodeInfo.value = ''
  form.value = Object.fromEntries(props.fields.map((field) => {
    let value = row ? readPath(row, field.path || field.name) : field.default
    if (field.relation && row) value = row[field.relation]?.id ?? ''
    if (field.type === 'datetime-local' && value) value = String(value).slice(0, 16)
    if (field.type === 'checkbox') value = Boolean(value)
    return [field.name, value ?? '']
  }))
  error.value = ''
  dialog.value = true
}

watch(() => form.value.vin, () => {
  vinConsent.value = false
  vinDecodeError.value = ''
  vinDecodeInfo.value = ''
})

async function decodeVehicleVin() {
  const vin = String(form.value.vin ?? '').trim().toUpperCase()
  if (!vinConsent.value) {
    vinDecodeError.value = 'Confirm permission before sending this VIN to the external decoder.'
    return
  }
  if (!/^[A-HJ-NPR-Z0-9]{17}$/.test(vin)) {
    vinDecodeError.value = 'Enter a valid 17-character VIN (letters I, O and Q are not used).'
    return
  }

  vinDecoding.value = true
  vinDecodeError.value = ''
  vinDecodeInfo.value = ''
  try {
    const result = await apiService.decodeVin(vin, true)
    form.value.vin = result.vin || vin
    if (result.make) form.value.make = result.make
    if (result.model) form.value.model = result.model
    if (result.year) form.value.year = result.year
    if (result.engineCode) form.value.engineCode = result.engineCode
    vinDecodeInfo.value = result.note || 'Review the decoded details; mileage must be entered manually.'
  } catch (reason) {
    vinDecodeError.value = getErrorMessage(reason)
  } finally {
    vinDecoding.value = false
  }
}

function payloadFromForm() {
  const payload = {}
  props.fields.forEach((field) => {
    const value = form.value[field.name]
    if (field.type === 'number' && value !== '') {
      payload[field.name] = Number(value)
    } else if (field.type === 'checkbox') {
      payload[field.name] = Boolean(value)
    } else {
      payload[field.name] = value
    }
  })
  return payload
}

async function save() {
  saving.value = true
  error.value = ''
  try {
    const payload = payloadFromForm()
    if (editing.value?.id != null) await apiService.update(props.resource, editing.value.id, payload)
    else await apiService.create(props.resource, payload)
    dialog.value = false
    emit('refresh')
  } catch (reason) {
    error.value = getErrorMessage(reason)
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  if (!window.confirm(`Delete this ${props.title.toLowerCase().replace(/s$/, '')}? This action cannot be undone.`)) return
  deleting.value = row.id
  error.value = ''
  try {
    await apiService.remove(props.resource, row.id)
    emit('refresh')
  } catch (reason) {
    error.value = getErrorMessage(reason)
  } finally {
    deleting.value = null
  }
}

watch(() => props.fields, () => {
  if (dialog.value) openEditor(editing.value)
})
</script>

<template>
  <section class="page-section">
    <header class="page-heading">
      <div>
        <p class="eyebrow">WORKSHOP MANAGEMENT</p>
        <h1>{{ title }}</h1>
        <p class="muted">{{ description }}</p>
      </div>
      <v-btn color="accent" prepend-icon="mdi-plus" rounded="lg" @click="openEditor()">Add {{ singularTitle }}</v-btn>
    </header>

    <v-alert v-if="error && !dialog" type="error" variant="tonal" closable class="mb-4">{{ error }}</v-alert>
    <v-card class="panel-card" rounded="xl" elevation="0">
      <div class="table-toolbar">
        <div class="section-title">All records <span class="count-pill">{{ filteredRows.length }}</span></div>
        <v-text-field v-model="search" density="compact" variant="outlined" prepend-inner-icon="mdi-magnify" placeholder="Search records" hide-details clearable max-width="280" />
      </div>
      <v-data-table :headers="columns" :items="filteredRows" :items-per-page="8" class="data-table">
        <template v-for="column in columns.filter((item) => item.key !== 'actions')" #[`item.${column.key}`]="{ item }" :key="column.key">
          <span v-if="column.chip" class="status-chip" :class="display(item, column).toLowerCase()">{{ display(item, column) }}</span>
          <span v-else>{{ display(item, column) }}</span>
        </template>
        <template #item.actions="{ item }">
          <div class="table-actions">
            <v-btn icon="mdi-pencil-outline" size="small" variant="text" aria-label="Edit" @click="openEditor(item)" />
            <v-btn icon="mdi-delete-outline" size="small" variant="text" color="error" aria-label="Delete" :loading="deleting === item.id" @click="remove(item)" />
          </div>
        </template>
        <template #no-data>
          <div class="empty-state"><v-icon icon="mdi-database-search-outline" size="34" /><p>No records found. Add one to get started.</p></div>
        </template>
      </v-data-table>
    </v-card>

    <v-dialog v-model="dialog" max-width="620">
      <v-card rounded="xl" class="editor-card">
        <v-card-title class="dialog-title">{{ editing ? 'Edit' : 'Add' }} {{ singularTitle }}</v-card-title>
        <v-card-text>
          <v-alert v-if="error" type="error" variant="tonal" class="mb-4">{{ error }}</v-alert>
          <div class="form-grid">
            <v-select
              v-for="field in fields.filter((item) => item.type === 'select')"
              :key="field.name"
              v-model="form[field.name]"
              :label="field.label"
              :items="field.options"
              :item-title="field.itemTitle || 'title'"
              :item-value="field.itemValue || 'value'"
              :rules="field.required ? [(value) => value !== '' && value != null || `${field.label} is required`] : []"
              :required="field.required"
              variant="outlined"
              density="comfortable"
              :class="field.class"
            />
            <v-checkbox
              v-for="field in fields.filter((item) => item.type === 'checkbox')"
              :key="field.name"
              v-model="form[field.name]"
              :label="field.label"
              hide-details
              class="form-checkbox"
            />
            <v-textarea
              v-for="field in fields.filter((item) => item.type === 'textarea')"
              :key="field.name"
              v-model="form[field.name]"
              :label="field.label"
              :required="field.required"
              :rules="field.required ? [(value) => !!value || `${field.label} is required`] : []"
              variant="outlined"
              rows="3"
              class="form-wide"
            />
            <v-text-field
              v-for="field in fields.filter((item) => !['select', 'checkbox', 'textarea'].includes(item.type))"
              :key="field.name"
              v-model="form[field.name]"
              :label="field.label"
              :type="field.type || 'text'"
              :required="field.required"
              :rules="field.required ? [(value) => value !== '' && value != null || `${field.label} is required`] : []"
              :min="field.min"
              :max="field.max"
              :maxlength="field.maxlength"
              :hint="field.hint"
              :persistent-hint="Boolean(field.hint)"
              variant="outlined"
              density="comfortable"
              :class="field.class"
            />
            <div v-if="resource === 'vehicles' && fields.some((field) => field.name === 'vin')" class="form-wide">
              <v-checkbox
                v-model="vinConsent"
                label="I confirm I have permission to send this VIN to NHTSA vPIC."
                hide-details
                density="compact"
              />
              <p class="muted text-caption mb-2">
                The VIN is sent over HTTPS to NHTSA in the United States. This app does not store the lookup, but NHTSA may log requests under its own policies.
                Results may be incomplete for European vehicles; mileage and engine code must be checked or entered manually.
              </p>
              <v-btn
                variant="tonal"
                color="primary"
                :loading="vinDecoding"
                :disabled="!vinConsent || saving"
                @click="decodeVehicleVin"
              >
                Decode VIN
              </v-btn>
              <v-alert v-if="vinDecodeError" type="error" variant="tonal" density="compact" class="mt-3">
                {{ vinDecodeError }}
              </v-alert>
              <v-alert v-if="vinDecodeInfo" type="info" variant="tonal" density="compact" class="mt-3">
                {{ vinDecodeInfo }}
              </v-alert>
            </div>
          </div>
        </v-card-text>
        <v-card-actions class="dialog-actions">
          <v-spacer />
          <v-btn variant="text" @click="dialog = false">Cancel</v-btn>
          <v-btn color="accent" :loading="saving" @click="save">{{ editing ? 'Save changes' : 'Create record' }}</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </section>
</template>
