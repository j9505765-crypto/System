package com.system.habits

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.system.habits.ui.SystemAppRoot
import com.system.habits.ui.SystemViewModel

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_DESTINATION = "levelup_destination"
        const val EXTRA_ACCOUNT_ID = "levelup_account_id"
    }

    private var destination by mutableStateOf<String?>(null)
    private var destinationAccountId by mutableStateOf<String?>(null)
    private var destinationNonce by mutableLongStateOf(0L)

    private fun readDestination(intent: Intent?) {
        destination = intent?.getStringExtra(EXTRA_DESTINATION)
        destinationAccountId = intent?.getStringExtra(EXTRA_ACCOUNT_ID)
        destinationNonce += 1L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readDestination(intent)
        val app = application as SystemApplication
        setContent {
            val vm: SystemViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return SystemViewModel(app) as T
                    }
                }
            )
            SystemAppRoot(
                vm = vm,
                destination = destination,
                destinationAccountId = destinationAccountId,
                destinationNonce = destinationNonce
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readDestination(intent)
    }
}
