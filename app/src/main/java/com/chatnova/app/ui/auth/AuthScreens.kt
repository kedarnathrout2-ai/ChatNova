package com.chatnova.app.ui.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.chatnova.app.data.Country
import com.chatnova.app.data.Countries
import com.chatnova.app.data.Repositories
import com.chatnova.app.ui.components.ChatNovaLogo
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.util.findActivity

@Composable
fun AuthScreen(repos: Repositories) {
    val vm: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AuthViewModel(repos) }
        },
    )
    val state by vm.state.collectAsState()
    val activity = LocalContext.current.findActivity()
    var pickingCountry by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ChatNovaLogo(logoSize = 88.dp)
        Text(
            text = "ChatNova mein swagat hai",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 20.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Apna mobile number daalein. Hum ek code bhejenge.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            textAlign = TextAlign.Center,
        )

        if (activity == null) {
            ErrorLine(text = "Ye screen abhi khul nahi sakti. App dobara kholein.")
            return@Column
        }

        when (state.step) {
            AuthStep.PHONE -> PhoneStep(
                state = state,
                onOpenCountries = { pickingCountry = true },
                onNationalChange = vm::onNationalChange,
                onSend = { vm.sendCode(activity) },
            )
            AuthStep.CODE -> CodeStep(
                state = state,
                onCodeChange = vm::onCodeChange,
                onVerify = vm::verifyCode,
                onResend = { vm.resendCode(activity) },
                onChangeNumber = vm::backToPhone,
            )
        }

        if (pickingCountry) {
            CountryPickerDialog(
                onPick = {
                    vm.onCountryChange(it)
                    pickingCountry = false
                },
                onDismiss = { pickingCountry = false },
            )
        }
    }
}

@Composable
private fun PhoneStep(
    state: AuthUiState,
    onOpenCountries: () -> Unit,
    onNationalChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onClick = onOpenCountries, enabled = !state.busy) {
            Text("+${state.country.dialCode} ${state.country.iso}")
        }
        OutlinedTextField(
            value = state.nationalInput,
            onValueChange = onNationalChange,
            label = { Text("Mobile number") },
            singleLine = true,
            enabled = !state.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.weight(1f),
        )
    }
    ErrorLine(text = state.error, modifier = Modifier.padding(top = 12.dp))
    Button(
        onClick = onSend,
        enabled = !state.busy,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(top = 16.dp),
    ) {
        Text(if (state.busy) "Code bheja ja raha hai..." else "Code bhejein")
    }
}

@Composable
private fun CodeStep(
    state: AuthUiState,
    onCodeChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onChangeNumber: () -> Unit,
) {
    Text(
        text = state.info.orEmpty(),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
    )
    OutlinedTextField(
        value = state.codeInput,
        onValueChange = onCodeChange,
        label = { Text("6 digit code") },
        singleLine = true,
        enabled = !state.busy,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
    )
    ErrorLine(text = state.error, modifier = Modifier.padding(top = 12.dp))
    Button(
        onClick = onVerify,
        enabled = !state.busy,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(top = 16.dp),
    ) {
        Text(if (state.busy) "Check ho raha hai..." else "Verify karein")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TextButton(onClick = onChangeNumber, enabled = !state.busy) {
            Text("Number badlein")
        }
        TextButton(
            onClick = onResend,
            enabled = !state.busy && state.resendSecondsLeft == 0,
        ) {
            val wait = state.resendSecondsLeft
            Text(if (wait > 0) "Dobara bhejein ($wait s)" else "Code dobara bhejein")
        }
    }
}

@Composable
private fun CountryPickerDialog(onPick: (Country) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Band karein") }
        },
        title = { Text("Country chuniye") },
        text = {
            LazyColumn(modifier = Modifier.height(360.dp)) {
                items(Countries.all) { country ->
                    Text(
                        text = "${country.name}  +${country.dialCode}",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(country) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
    )
}
