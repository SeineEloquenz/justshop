package nz.eloque.justshop.ui.shopping_list

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nz.eloque.compose_kit.input.SubmittableTextField
import nz.eloque.justshop.R
import nz.eloque.justshop.model.auth.launchLogin
import nz.eloque.justshop.model.shopping_list.ShoppingItem
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

private val OFFLINE_NOTICE_DELAY = 2.seconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListView(
    shoppingListViewModel: ShoppingListViewModel,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier
) {
    val shoppingListUiState by shoppingListViewModel.items.collectAsStateWithLifecycle()
    val signInRequired by shoppingListViewModel.signInRequired.collectAsStateWithLifecycle()
    val connected by shoppingListViewModel.connected.collectAsStateWithLifecycle()
    var showOffline by remember { mutableStateOf(false) }
    val loginUrl by shoppingListViewModel.loginUrl.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notSaved = stringResource(R.string.change_not_saved)
    val loginFailed = stringResource(R.string.login_failed)

    LaunchedEffect(Unit) {
        shoppingListViewModel.updateFailed.collect {
            Toast.makeText(context, notSaved, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        shoppingListViewModel.signInFailed.collect {
            Toast.makeText(context, loginFailed, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(connected) {
        if (!connected) delay(OFFLINE_NOTICE_DELAY)
        showOffline = !connected
    }

    LaunchedEffect(loginUrl) {
        loginUrl?.let {
            launchLogin(context, it)
            shoppingListViewModel.loginLaunched()
        }
    }

    Column(
        modifier = modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.Bottom
    ) {
        if (signInRequired) {
            ElevatedCard(modifier = Modifier.fillMaxWidth().padding(5.dp)) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.sign_in_required), modifier = Modifier.weight(1f))
                    TextButton(onClick = shoppingListViewModel::signIn) {
                        Text(stringResource(R.string.sign_in))
                    }
                }
            }
        }
        if (showOffline && !signInRequired) {
            OfflineBanner()
        }
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = shoppingListUiState.size)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(9f)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) {
            items(shoppingListUiState) { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ShoppingItemCard(
                        itemContent = item.content,
                        checkedState = item.checked,
                        onCheckedChange = { shoppingListViewModel.updateItem(item.copy(checked = it)) },
                        onEdit = { shoppingListViewModel.updateItem(item.copy(content = it)) },
                    )
                }
            }
        }
        val coroutineScope = rememberCoroutineScope()
        SubmittableTextField(
            label = stringResource(R.string.item),
            imageVector = Icons.Filled.Done,
            initialValue = "",
            onSubmit = {
                coroutineScope.launch {
                    listState.animateScrollToItem(shoppingListUiState.size)
                }
                shoppingListViewModel.updateItem(ShoppingItem(UUID.randomUUID(), it, checked = false))
            }
        )
    }
}

@Composable
private fun OfflineBanner() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(5.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = Icons.Default.CloudOff, contentDescription = null)
            Column {
                Text(stringResource(R.string.offline), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.offline_hint), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Preview
@Composable
private fun OfflineBannerPreview() {
    OfflineBanner()
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ShoppingItemCard(
    itemContent: String,
    checkedState: Boolean,
    onCheckedChange: (Boolean) -> Unit = {},
    onEdit: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val openEditDialog = remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(5.dp)
            .alpha(if (checkedState) 0.25f else 1.0f)
            .combinedClickable(
                onClick = {
                    onCheckedChange.invoke(!checkedState)
                },
                onLongClick = {
                    openEditDialog.value = true
                },
            )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Checkbox(
                checked = checkedState,
                onCheckedChange = null
            )
            Text(
                text = itemContent,
            )
        }
    }
    if (openEditDialog.value) {
        Dialog(
            onDismissRequest = { openEditDialog.value = false }
        ) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp)
                ) {
                    SubmittableTextField(
                        label = stringResource(R.string.item),
                        initialValue = itemContent,
                        imageVector = Icons.Default.Done,
                        clearOnSubmit = false,
                        onSubmit = {
                            onEdit.invoke(it)
                            openEditDialog.value = false
                        }
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun ShoppingItemCardPreview() {
    ShoppingItemCard("hello", false)
}
