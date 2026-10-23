package nz.eloque.justshop.ui.shopping_list

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nz.eloque.justshop.model.auth.AuthStore
import nz.eloque.justshop.model.auth.OidcLogin
import nz.eloque.justshop.model.shopping_list.ShoppingItem
import nz.eloque.justshop.model.shopping_list.ShoppingListRepository
import javax.inject.Inject

@HiltViewModel
class ShoppingListViewModel @Inject constructor(
    private val shoppingListRepository: ShoppingListRepository,
    private val authStore: AuthStore,
    private val oidcLogin: OidcLogin,
) : ViewModel() {

    val items: StateFlow<List<ShoppingItem>> = shoppingListRepository.items.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val connected: StateFlow<Boolean> = shoppingListRepository.connected

    val signInRequired: StateFlow<Boolean> = authStore.signInRequired

    private val _loginUrl = MutableStateFlow<Uri?>(null)
    val loginUrl: StateFlow<Uri?> = _loginUrl.asStateFlow()

    fun signIn() {
        viewModelScope.launch {
            try {
                _loginUrl.value = oidcLogin.start(authStore.serverUrl)
            } catch (e: Exception) {
                Log.w(TAG, "Starting login failed", e)
                _signInFailed.send(Unit)
            }
        }
    }

    private val _signInFailed = Channel<Unit>(Channel.CONFLATED)
    val signInFailed: Flow<Unit> = _signInFailed.receiveAsFlow()

    fun loginLaunched() {
        _loginUrl.value = null
    }

    private val _updateFailed = Channel<Unit>(Channel.CONFLATED)
    val updateFailed: Flow<Unit> = _updateFailed.receiveAsFlow()

    fun updateItem(shoppingItem: ShoppingItem) {
        viewModelScope.launch {
            if (!shoppingListRepository.update(shoppingItem)) {
                _updateFailed.send(Unit)
            }
        }
    }

    fun deleteChecked() {
        viewModelScope.launch {
            shoppingListRepository.deleteChecked()
        }
    }

    companion object {
        private const val TAG = "ShoppingListViewModel"
    }
}
