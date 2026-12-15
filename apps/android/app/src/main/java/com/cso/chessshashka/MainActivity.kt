package com.cso.chessshashka

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cso.chessshashka.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val deepLinkCode = intent?.data?.lastPathSegment?.takeIf {
            intent?.data?.path?.startsWith("/play/") == true
        }
        setContent {
            MainScreen(initialJoinCode = deepLinkCode)
        }
    }
}
