package com.merfix.kendali

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.merfix.kendali.data.AppMode
import com.merfix.kendali.data.AppPrefs
import com.merfix.kendali.guard.GuardService
import com.merfix.kendali.messaging.PendingRequestWorker
import androidx.compose.ui.platform.LocalContext
import com.merfix.kendali.lock.LockController
import com.merfix.kendali.ui.ModeSelectScreen
import com.merfix.kendali.ui.child.ChildHomeScreen
import com.merfix.kendali.ui.child.ChildPairScreen
import com.merfix.kendali.ui.parent.ParentHomeScreen
import com.merfix.kendali.ui.parent.ParentLoginScreen
import com.merfix.kendali.ui.theme.KendaliTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = (application as KendaliApp).prefs
        setContent {
            KendaliTheme { AppRoot(prefs, onChildPaired = { (application as KendaliApp).onChildPaired() }) }
        }
    }

    override fun onResume() {
        super.onResume()
        // HP anak: kalau status terakhir "terkunci", kembali ke layar kunci (juga saat offline).
        LockController.enforce(this)
        GuardService.start(this)
    }
}

/** Status layar teratas. Mode anak baru disimpan permanen setelah pairing berhasil. */
private enum class Screen { MODE_SELECT, PARENT, CHILD_PAIR, CHILD_HOME }

@Composable
private fun AppRoot(prefs: AppPrefs, onChildPaired: () -> Unit) {
    var screen by remember {
        mutableStateOf(
            when {
                prefs.isChildPaired -> Screen.CHILD_HOME
                prefs.mode == AppMode.PARENT -> Screen.PARENT
                else -> Screen.MODE_SELECT
            }
        )
    }
    val user by rememberAuthUser()
    val context = LocalContext.current

    when (screen) {
        Screen.MODE_SELECT -> ModeSelectScreen(
            onParent = {
                prefs.mode = AppMode.PARENT
                screen = Screen.PARENT
            },
            onChild = { screen = Screen.CHILD_PAIR },
        )

        Screen.PARENT -> {
            val u = user
            if (u == null || u.isAnonymous) {
                ParentLoginScreen(
                    onChangeMode = {
                        prefs.mode = AppMode.NONE
                        screen = Screen.MODE_SELECT
                    },
                )
            } else {
                ParentHomeScreen(
                    parentUid = u.uid,
                    email = u.email.orEmpty(),
                    onLogout = {
                        PendingRequestWorker.cancel(context)
                        FirebaseAuth.getInstance().signOut()
                    },
                )
            }
        }

        Screen.CHILD_PAIR -> ChildPairScreen(
            onBack = { screen = Screen.MODE_SELECT },
            onPaired = { parentUid ->
                prefs.parentUid = parentUid
                prefs.mode = AppMode.CHILD
                onChildPaired()
                screen = Screen.CHILD_HOME
            },
        )

        Screen.CHILD_HOME -> ChildHomeScreen(childUid = user?.uid)
    }
}

@Composable
private fun rememberAuthUser() = remember { mutableStateOf<FirebaseUser?>(FirebaseAuth.getInstance().currentUser) }
    .also { state ->
        DisposableEffect(Unit) {
            val auth = FirebaseAuth.getInstance()
            val listener = FirebaseAuth.AuthStateListener { state.value = it.currentUser }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
    }
