<script setup>
import { ref } from 'vue'
import { apiService, getErrorMessage } from '../services/api'

const emit = defineEmits(['authenticated'])
const email = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')

async function signIn() {
  loading.value = true
  error.value = ''
  try {
    const response = await apiService.login({ email: email.value.trim(), password: password.value })
    if (!['ADMIN', 'MECHANIC'].includes(response?.user?.role)) {
      error.value = 'This console is for workshop staff. Clients should sign in from the mobile app.'
      return
    }
    emit('authenticated', response)
  } catch (reason) {
    error.value = getErrorMessage(reason)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="auth-screen">
    <v-card class="auth-card" rounded="xl" elevation="0">
      <div class="brand-mark auth-mark"><v-icon icon="mdi-wrench-clock" size="21" /></div>
      <p class="eyebrow">SMART AUTO SERVICE</p>
      <h1>Workshop sign in</h1>
      <p class="muted">Sign in with your administrator or mechanic account.</p>
      <v-alert v-if="error" type="error" variant="tonal" class="my-5">{{ error }}</v-alert>
      <v-form class="auth-form" @submit.prevent="signIn">
        <v-text-field
          v-model="email"
          label="Email"
          type="email"
          autocomplete="username"
          required
          variant="outlined"
        />
        <v-text-field
          v-model="password"
          label="Password"
          type="password"
          autocomplete="current-password"
          required
          variant="outlined"
        />
        <v-btn type="submit" color="accent" size="large" block :loading="loading">Sign in</v-btn>
      </v-form>
    </v-card>
  </main>
</template>
