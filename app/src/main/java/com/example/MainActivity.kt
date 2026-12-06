package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.navigation.HbaRootApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as HbaApplication
        setContent {
            val mainViewModel: MainViewModel = viewModel(
                factory = MainViewModel.factory(app.container.repository)
            )
            HbaRootApp(viewModel = mainViewModel)
        }
    }
}
