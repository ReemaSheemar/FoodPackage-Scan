package com.akshi.app.ui

import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.CompletableDeferred

/** Lets a voice conversation ask for permissions and wait for the answer. */
@Composable
fun rememberPermissionRequest(): suspend (Array<String>) -> Map<String, Boolean> {
    val pending = remember { arrayOfNulls<CompletableDeferred<Map<String, Boolean>>>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        pending[0]?.complete(it)
    }
    return remember(launcher) {
        { permissions ->
            val d = CompletableDeferred<Map<String, Boolean>>()
            pending[0] = d
            launcher.launch(permissions)
            d.await()
        }
    }
}

/** Lets a voice conversation open another screen (like the Google account picker) and wait for its result. */
@Composable
fun rememberActivityResult(): suspend (Intent) -> ActivityResult {
    val pending = remember { arrayOfNulls<CompletableDeferred<ActivityResult>>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        pending[0]?.complete(it)
    }
    return remember(launcher) {
        { intent ->
            val d = CompletableDeferred<ActivityResult>()
            pending[0] = d
            runCatching { launcher.launch(intent) }.onFailure { d.complete(ActivityResult(Activity.RESULT_CANCELED, null)) }
            d.await()
        }
    }
}

fun googleAccountPicker(): Intent =
    AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)

fun ActivityResult.accountName(): String? =
    if (resultCode == Activity.RESULT_OK) data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME) else null
