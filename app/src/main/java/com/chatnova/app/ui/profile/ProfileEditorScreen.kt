package com.chatnova.app.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.compose.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import coil.compose.AsyncImage
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.UserProfile
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.ProfileAvatar

enum class ProfileEditorMode { SETUP, EDIT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorScreen(
    repos: Repositories,
    mode: ProfileEditorMode,
    initial: UserProfile?,
    onDone: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val uid = repos.auth.currentUid
    if (uid == null) {
        ErrorLine(text = "Login dobara karein")
        return
    }
    val appContext = LocalContext.current.applicationContext
    val vm: ProfileEditorViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ProfileEditorViewModel(repos, appContext, uid, initial) }
        },
    )
    val state by vm.state.collectAsState()

    LaunchedEffect(state.saved) {
        if (state.saved) onDone()
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        vm.onPhotoPicked(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (mode == ProfileEditorMode.SETUP) "Profile banayein" else "Profile edit karein")
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (mode == ProfileEditorMode.SETUP) {
                Text(
                    text = "Ye jaankari dusre log dekh sakte hain. Phone number kisi ko nahi dikhaya jayega.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }

            val preview = state.pickedPhoto
            if (preview != null) {
                AsyncImage(
                    model = preview,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(96.dp).clip(CircleShape),
                )
            } else {
                ProfileAvatar(photoUrl = state.currentPhotoUrl, name = state.fullName, avatarSize = 96.dp)
            }
            OutlinedButton(
                onClick = { photoPicker.launch("image/*") },
                enabled = !state.busy,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Photo chuniye")
            }

            OutlinedTextField(
                value = state.fullName,
                onValueChange = vm::onNameChange,
                label = { Text("Poora naam") },
                singleLine = true,
                enabled = !state.busy,
                supportingText = { Text("${state.fullName.length}/$FULL_NAME_MAX") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            )
            OutlinedTextField(
                value = state.username,
                onValueChange = vm::onUsernameChange,
                label = { Text("Username") },
                prefix = { Text("@") },
                singleLine = true,
                enabled = !state.busy,
                isError = state.usernameError != null,
                supportingText = {
                    Text(state.usernameError ?: "3 se 24 letters. a-z, 0-9, _ aur . chal sakte hain")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )
            OutlinedTextField(
                value = state.bio,
                onValueChange = vm::onBioChange,
                label = { Text("Bio") },
                enabled = !state.busy,
                minLines = 2,
                supportingText = { Text("${state.bio.length}/$BIO_MAX") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )

            ErrorLine(text = state.error, modifier = Modifier.padding(top = 12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = vm::save,
                    enabled = !state.busy,
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(if (state.busy) "Save ho raha hai..." else "Save karein")
                }
            }
        }
    }
}
