package com.nedal.cinejoyremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nedal.cinejoyremote.presentation.AuthViewModel
import com.nedal.cinejoyremote.ui.v3.V3Radius
import com.nedal.cinejoyremote.ui.v3.V3Space
import com.nedal.cinejoyremote.ui.v3.V3Type
import com.nedal.cinejoyremote.ui.v3.v3

private const val MIN_PASSWORD = 6

@Composable
fun AuthScreen(vm: AuthViewModel = viewModel()) {
    val c = v3
    val ui by vm.ui.collectAsState()
    var email by rememberSaveable { mutableStateOf("") }
    // Not saveable: a password does not belong in the saved instance state.
    var password by remember { mutableStateOf("") }
    val valid = email.contains("@") && password.length >= MIN_PASSWORD

    // Edge-to-edge: pad for the status/navigation bars and let the keyboard
    // push the form up instead of covering the password field.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(V3Space.xl),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("CineJoy Remote", style = V3Type.screenTitle, color = c.text)
        Spacer(Modifier.height(V3Space.xs))
        Text("Sign in with the same account you use on your PC.", style = V3Type.body14, color = c.textSecondary)
        Spacer(Modifier.height(V3Space.xl))
        OutlinedTextField(
            value = email,
            onValueChange = { email = it.trim(); vm.clearError() },
            label = { Text("Email") },
            singleLine = true,
            shape = RoundedCornerShape(V3Radius.field),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(V3Space.md))
        PasswordField(
            value = password,
            onChange = { password = it; vm.clearError() },
            onDone = { if (valid && !ui.busy) vm.signIn(email, password) },
        )
        ui.error?.let {
            Spacer(Modifier.height(V3Space.md))
            Text(it, style = V3Type.body14, color = c.error)
        }
        if (ui.pendingConfirm) {
            Spacer(Modifier.height(V3Space.md))
            Text(
                "Account created. Open the link in the confirmation email, then sign in here.",
                style = V3Type.body14,
                color = c.success,
            )
        }
        Spacer(Modifier.height(V3Space.xl))
        Button(
            onClick = { vm.signIn(email, password) },
            enabled = valid && !ui.busy,
            shape = RoundedCornerShape(V3Radius.sm),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text(if (ui.busy) "Signing in…" else "Sign in", style = V3Type.chip) }
        TextButton(
            onClick = { vm.signUp(email, password) },
            enabled = valid && !ui.busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Create an account with these details", style = V3Type.chip) }
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("Password") },
        supportingText = { Text("At least $MIN_PASSWORD characters") },
        singleLine = true,
        shape = RoundedCornerShape(V3Radius.field),
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = {
            IconButton(onClick = { shown = !shown }) {
                Icon(
                    if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (shown) "Hide password" else "Show password",
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
