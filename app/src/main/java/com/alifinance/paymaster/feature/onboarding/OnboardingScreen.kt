package com.alifinance.paymaster.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.ui.CurrencySelector
import com.alifinance.paymaster.core.ui.PmBackgroundBox
import com.alifinance.paymaster.core.ui.PmButton
import com.alifinance.paymaster.core.ui.PmCard
import com.alifinance.paymaster.data.AppSettings
import com.alifinance.paymaster.data.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    val state = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    fun setCurrency(code: String) = viewModelScope.launch { settings.setDefaultCurrency(code) }
    /** Navigation follows the stored setting, so finishing only records it. */
    fun finish() = viewModelScope.launch { settings.setOnboarded() }
}

private data class Page(val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: Int, val msg: Int)

private val pages = listOf(
    Page(Icons.Default.AccountBalanceWallet, R.string.onb1_title, R.string.onb1_msg),
    Page(Icons.Default.EventRepeat, R.string.onb2_title, R.string.onb2_msg),
    Page(Icons.Default.Lock, R.string.onb3_title, R.string.onb3_msg),
)

@Composable
fun OnboardingScreen(vm: OnboardingViewModel = hiltViewModel()) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val settings by vm.state.collectAsStateWithLifecycle()
    val last = pager.currentPage == pages.lastIndex
    PmBackgroundBox {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { vm.finish() }, modifier = Modifier.testTag("onboarding_skip")) {
                    Text(stringResource(R.string.skip), color = Color.White)
                }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                val p = pages[i]
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(112.dp).clip(CircleShape).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                        Icon(p.icon, null, Modifier.size(56.dp), tint = Color.White)
                    }
                    Spacer(Modifier.height(32.dp))
                    Text(stringResource(p.title), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(p.msg), color = Color(0xDDFFFFFF), fontSize = 16.sp, textAlign = TextAlign.Center)
                    if (i == pages.lastIndex) {
                        Spacer(Modifier.height(32.dp))
                        PmCard {
                            CurrencySelector(stringResource(R.string.default_currency), settings.defaultCurrency, vm::setCurrency)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.Center) {
                pages.indices.forEach { i ->
                    Box(
                        Modifier.padding(4.dp).size(8.dp).clip(CircleShape)
                            .background(if (i == pager.currentPage) Color.White else Color(0x66FFFFFF)),
                    )
                }
            }
            PmButton(
                onClick = { if (last) vm.finish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                modifier = Modifier.fillMaxWidth().testTag(if (last) "onboarding_start" else "onboarding_next"),
            ) { Text(stringResource(if (last) R.string.get_started else R.string.next).uppercase()) }
        }
    }
}
