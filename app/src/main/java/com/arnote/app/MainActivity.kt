package com.arnote.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.arnote.app.ui.space.SpaceListScreen
import com.arnote.app.ui.ar.ArMemoActivity
import com.arnote.app.ui.theme.ARNoteTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ARNoteTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    RootNav()
                }
            }
        }
    }
}

@Composable
private fun RootNav() {
    val context = LocalContext.current
    SpaceListScreen(
        onEnterSpace = { space ->
            val i = Intent(context, ArMemoActivity::class.java)
                .putExtra(ArMemoActivity.EXTRA_SPACE_ID, space.id)
            context.startActivity(i)
        }
    )
}
