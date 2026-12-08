import React, { useState } from "react";
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  SafeAreaView,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";
import { getErrorMessage, login, registerClient } from "./api";
import type { AuthResponse } from "./api";

type Props = {
  onAuthenticated: (response: AuthResponse) => void;
};

export default function AuthScreen({ onAuthenticated }: Props) {
  const [registering, setRegistering] = useState(false);
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  const submit = async () => {
    setLoading(true);
    setError("");
    try {
      const response = registering
        ? await registerClient({
            fullName: fullName.trim(),
            email: email.trim(),
            password,
            phone: phone.trim() || undefined,
          })
        : await login({ email: email.trim(), password });
      if (response.user.role !== "CLIENT") {
        setError("The mobile app is for client accounts. Use the workshop console for staff accounts.");
        return;
      }
      onAuthenticated(response);
    } catch (reason) {
      setError(getErrorMessage(reason));
    } finally {
      setLoading(false);
    }
  };

  return (
    <SafeAreaView style={styles.safe}>
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === "ios" ? "padding" : undefined}
      >
        <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
          <View style={styles.brandIcon}><Text style={styles.brandGlyph}>✦</Text></View>
          <Text style={styles.eyebrow}>SMART AUTO SERVICE</Text>
          <Text style={styles.title}>{registering ? "Create your account" : "Welcome back"}</Text>
          <Text style={styles.subtitle}>
            {registering
              ? "Create a client account to add your car and book service."
              : "Sign in to see your vehicles, appointments, and invoices."}
          </Text>

          {error ? <Text accessibilityRole="alert" style={styles.error}>{error}</Text> : null}
          {registering ? (
            <>
              <Text style={styles.label}>FULL NAME</Text>
              <TextInput
                autoCapitalize="words"
                value={fullName}
                onChangeText={setFullName}
                placeholder="Your name"
                style={styles.input}
              />
              <Text style={styles.label}>PHONE <Text style={styles.optional}>(optional)</Text></Text>
              <TextInput
                keyboardType="phone-pad"
                value={phone}
                onChangeText={setPhone}
                placeholder="+40..."
                style={styles.input}
              />
            </>
          ) : null}
          <Text style={styles.label}>EMAIL</Text>
          <TextInput
            autoCapitalize="none"
            autoComplete="email"
            keyboardType="email-address"
            value={email}
            onChangeText={setEmail}
            placeholder="you@example.com"
            style={styles.input}
          />
          <Text style={styles.label}>PASSWORD</Text>
          <TextInput
            autoComplete={registering ? "new-password" : "current-password"}
            secureTextEntry
            value={password}
            onChangeText={setPassword}
            placeholder={registering ? "At least 10 characters" : "Your password"}
            style={styles.input}
          />
          <Pressable disabled={loading} onPress={() => void submit()} style={styles.submit}>
            {loading ? <ActivityIndicator color="#fff" /> : (
              <Text style={styles.submitText}>{registering ? "Create account" : "Sign in"}</Text>
            )}
          </Pressable>
          <Pressable
            disabled={loading}
            onPress={() => {
              setRegistering((value) => !value);
              setError("");
            }}
            style={styles.switchButton}
          >
            <Text style={styles.switchText}>
              {registering ? "Already have an account? Sign in" : "New to the service? Create an account"}
            </Text>
          </Pressable>
        </ScrollView>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: "#f5f7fb" },
  flex: { flex: 1 },
  content: { flexGrow: 1, justifyContent: "center", paddingHorizontal: 26, paddingVertical: 36 },
  brandIcon: { width: 52, height: 52, borderRadius: 18, backgroundColor: "#315efb", alignItems: "center", justifyContent: "center", marginBottom: 22 },
  brandGlyph: { color: "#fff", fontSize: 26, fontWeight: "800" },
  eyebrow: { color: "#315efb", fontSize: 10, fontWeight: "800", letterSpacing: 1.7 },
  title: { color: "#17243a", fontSize: 29, fontWeight: "800", marginTop: 8 },
  subtitle: { color: "#728096", fontSize: 13, lineHeight: 20, marginTop: 8, marginBottom: 18 },
  label: { color: "#17243a", fontSize: 10, fontWeight: "800", letterSpacing: 1, marginTop: 14, marginBottom: 7 },
  optional: { color: "#728096", fontWeight: "500", letterSpacing: 0 },
  input: { minHeight: 48, borderRadius: 12, borderWidth: 1, borderColor: "#e5eaf2", backgroundColor: "#fff", paddingHorizontal: 13, color: "#17243a", fontSize: 14 },
  submit: { minHeight: 49, borderRadius: 13, backgroundColor: "#315efb", alignItems: "center", justifyContent: "center", marginTop: 22 },
  submitText: { color: "#fff", fontSize: 13, fontWeight: "800" },
  switchButton: { alignItems: "center", paddingVertical: 17 },
  switchText: { color: "#315efb", fontSize: 12, fontWeight: "700" },
  error: { color: "#9b3434", backgroundColor: "#fff0ef", borderRadius: 11, padding: 11, marginTop: 14, fontSize: 12, lineHeight: 17 },
});
