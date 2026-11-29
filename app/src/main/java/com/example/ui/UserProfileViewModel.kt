package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserProfile
import com.example.data.UserProfileRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UserProfileUiState {
    data object Loading : UserProfileUiState
    data class Success(val profile: UserProfile?) : UserProfileUiState
    data class Error(val message: String) : UserProfileUiState
}

class UserProfileViewModel(
    private val repository: UserProfileRepository,
    private val currentUserId: String
) : ViewModel() {

    val profileState: StateFlow<UserProfileUiState> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UserProfileUiState> { profile -> UserProfileUiState.Success(profile) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing user profile", rootError)
            emit(UserProfileUiState.Error(rootError.localizedMessage ?: "Failed to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UserProfileUiState.Loading
        )

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                val inferredMethod = if (!user.phoneNumber.isNullOrBlank() && user.email.isNullOrBlank()) {
                    "PHONE"
                } else {
                    "GOOGLE"
                }
                repository.upsertSignedInUserProfile(authMethod = inferredMethod)
            }
        }
    }

    fun updateProfile(displayName: String, phoneNumber: String?) {
        viewModelScope.launch {
            val result = repository.updateProfileDetails(
                userId = currentUserId,
                displayName = displayName,
                phoneNumber = phoneNumber
            )
            _actionMessage.value = if (result.isSuccess) {
                "መገለጫ ተዘምኗል • Profile saved"
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update profile"
            }
        }
    }

    fun markCreatorSupported() {
        viewModelScope.launch {
            val result = repository.markCreatorSupported(currentUserId)
            if (result.isSuccess) {
                _actionMessage.value =
                    "እናመሰግናለን! ማበረታቻ ስለሰጡ ከእንግዲህ ማስታወቂያ አይመጣም • Thank you! Ads disabled."
            }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    private companion object {
        const val TAG = "UserProfileVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
