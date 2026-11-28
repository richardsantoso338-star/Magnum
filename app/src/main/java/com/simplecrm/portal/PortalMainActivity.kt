package com.simplecrm.portal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplecrm.portal.data.local.CrmDatabase
import com.simplecrm.portal.data.local.DataStoreSessionStorage
import com.simplecrm.portal.data.repository.CustomerPortalRepository
import com.simplecrm.portal.ui.PortalViewModel
import com.simplecrm.portal.ui.SimpleCrmPortalApp

class PortalMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = CrmDatabase.getInstance(applicationContext)
        val sessionStorage = DataStoreSessionStorage(applicationContext)
        val repository = CustomerPortalRepository(
            database = database,
            sessionStorage = sessionStorage
        )

        setContent {
            val portalViewModel: PortalViewModel = viewModel(
                factory = PortalViewModel.Factory(repository)
            )
            SimpleCrmPortalApp(viewModel = portalViewModel)
        }
    }
}
