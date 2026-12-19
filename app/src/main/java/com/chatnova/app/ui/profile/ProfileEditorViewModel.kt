package com.chatnova.app.ui.profile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.SaveResult
import com.chatnova.app.data.UserProfile
import com.chatnova.app.data.friendlyError
import com.chatnova.app.util.ImageUtils
import com.chatnova.app.util.UsernameValidation
import com.chatnova.app.util.ValidationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val FULL_NAME_MAX = 50
const val BIO_MAX = 150

data class ProfileEditorState(
    val fullName: String = "",
    val username: String = "",
    val bio: String = "",
    val pickedPhoto: Uri? = null,
    val currentPhotoUrl: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val usernameError: String? = null,
    val saved: Boolean = false,
)

class ProfileEditorViewModel(
    private val repos: Repositories,
    private val appContext: Context,
    private val uid: String,
    initial: UserProfile?,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ProfileEditorState(
            fullName = initial?.fullName.orEmpty(),
            username = initial?.username.orEmpty(),
            bio = initial?.bio.orEmpty(),
            currentPhotoUrl = initial?.photoUrl,
        ),
    )
    val state: StateFlow<ProfileEditorState> = _state.asStateFlow()

    fun onNameChange(value: String) = _state.update { it.copy(fullName = value.take(FULL_NAME_MAX), error = null) }

    fun onUsernameChange(value: String) = _state.update {
        it.copy(
            username = value.lowercase().filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '.' }.take(24),
            usernameError = null,
            error = null,
        )
    }

    fun onBioChange(value: String) = _state.update { it.copy(bio = value.take(BIO_MAX), error = null) }

    fun onPhotoPicked(uri: Uri?) {
        if (uri != null) _state.update { it.copy(pickedPhoto = uri, error = null) }
    }

    fun save() {
        val current = _state.value
        if (current.busy) return

        val name = current.fullName.trim()
        if (name.isEmpty()) {
            _state.update { it.copy(error = "Apna naam daalein") }
            return
        }
        val username = when (val checked = UsernameValidation.validate(current.username)) {
            is ValidationResult.Invalid -> {
                _state.update { it.copy(usernameError = checked.message) }
                return
            }
            is ValidationResult.Valid -> checked.value
        }

        _state.update { it.copy(busy = true, error = null, usernameError = null) }
        viewModelScope.launch {
            try {
                var newPhotoUrl: String? = null
                val picked = current.pickedPhoto
                if (picked != null) {
                    val jpeg = withContext(Dispatchers.IO) {
                        ImageUtils.compressForProfile(appContext, picked)
                    }
                    if (jpeg == null) {
                        _state.update { it.copy(busy = false, error = "Ye photo nahi khul rahi. Dusri photo chuniye.") }
                        return@launch
                    }
                    newPhotoUrl = repos.users.uploadProfilePhoto(uid, jpeg)
                }

                val result = repos.users.saveProfile(
                    uid = uid,
                    fullName = name,
                    username = username,
                    bio = current.bio.trim(),
                    photoUrl = newPhotoUrl,
                    phone = repos.auth.currentPhone(),
                )
                when (result) {
                    SaveResult.Saved -> _state.update { it.copy(busy = false, saved = true, pickedPhoto = null) }
                    SaveResult.UsernameTaken -> _state.update {
                        it.copy(busy = false, usernameError = "Ye username le liya gaya hai. Koi aur chuniye.")
                    }
                    is SaveResult.Failed -> _state.update { it.copy(busy = false, error = result.message) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = friendlyError(e)) }
            }
        }
    }
}
