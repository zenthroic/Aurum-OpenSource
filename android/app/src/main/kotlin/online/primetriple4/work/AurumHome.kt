package online.primetriple4.work

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AurumHome(session: AuthSession, dark: MutableState<Boolean>, appName: String, onLogout: () -> Unit) {
    val ac = if (dark.value) DarkAC else LightAC
    SystemBarIcons(dark.value)
    val card = RoundedCornerShape(16.dp)
    // The key login may not return a username, and the key itself is never shown here.
    val name = session.username.ifEmpty { if (session.method == "Username") session.identity else "User" }

    Column(
        Modifier.fillMaxSize().background(ac.bg).aurora(ac).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LogoMark(ac, 28.dp)
            Spacer(Modifier.width(10.dp))
            Text(appName, color = ac.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            ThemeToggle(dark.value, ac) { dark.value = it }
        }

        Spacer(Modifier.height(56.dp))
        Text("Start Coding", color = ac.ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(32.dp))

        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(card).background(ac.win).border(1.dp, ac.edge, card).padding(18.dp),
        ) {
            Text("Logged in as", color = ac.dim, fontSize = 12.sp)
            Text(name, color = ac.ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            Detail(ac, "Login via", if (session.method == "Key") "License key" else "Username & password")
            Detail(ac, "Plan", session.plan)
            Detail(ac, "Days remaining", session.daysLeft.toString())
        }

        Spacer(Modifier.height(20.dp))
        Btn(ac, "Log out", Modifier.widthIn(max = 420.dp).fillMaxWidth()) { onLogout() }
    }
}

@Composable
private fun Detail(ac: AC, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = ac.dim, fontSize = 12.5.sp)
        Text(value, color = ac.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
    }
}
