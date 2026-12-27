package com.example.granularreport.ui.screens

import com.example.granularreport.ui.components.AppIcons
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.R
import com.example.granularreport.ui.theme.*

data class OnboardingPage(
    val titleRes: Int,
    val descRes: Int,
    val icon: ImageVector
)

@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    val pages = listOf(
        OnboardingPage(R.string.onboarding_title_1, R.string.onboarding_desc_1, AppIcons.Wave),
        OnboardingPage(R.string.onboarding_title_2, R.string.onboarding_desc_2, AppIcons.Library),
        OnboardingPage(R.string.onboarding_title_3, R.string.onboarding_desc_3, AppIcons.Grains),
        OnboardingPage(R.string.onboarding_title_4, R.string.onboarding_desc_4, AppIcons.Play)
    )

    var currentPage by remember { mutableIntStateOf(0) }
    val isLastPage = currentPage == pages.lastIndex

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Skip button at top-right
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (!isLastPage) {
                    TextButton(onClick = onComplete) {
                        Text(
                            stringResource(R.string.onboarding_skip),
                            color = TextMuted,
                            fontSize = 16.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.weight(0.15f))

            // Animated page content
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(300)) + slideInHorizontally(tween(300)) { direction * it / 4 }) togetherWith
                            (fadeOut(tween(200)) + slideOutHorizontally(tween(300)) { -direction * it / 4 })
                },
                label = "onboarding"
            ) { page ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Large icon/emoji for the page
                    Icon(pages[page].icon, null, Modifier.size(64.dp), tint = Accent)

                    Spacer(Modifier.height(32.dp))

                    Text(
                        stringResource(pages[page].titleRes),
                        color = TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(16.dp))

                    Text(
                        stringResource(pages[page].descRes),
                        color = TextSecondary,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 25.sp
                    )
                }
            }

            Spacer(Modifier.weight(0.3f))

            // Page indicators
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                pages.forEachIndexed { index, _ ->
                    val isActive = index == currentPage
                    val alpha by animateFloatAsState(
                        targetValue = if (isActive) 1f else 0.3f,
                        animationSpec = tween(300),
                        label = "dotAlpha"
                    )
                    Box(
                        Modifier
                            .size(if (isActive) 10.dp else 7.dp)
                            .alpha(alpha)
                            .clip(CircleShape)
                            .background(if (isActive) Accent else TextMuted)
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            // Action button
            Button(
                onClick = {
                    if (isLastPage) onComplete() else currentPage++
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = OnAccent
                )
            ) {
                Text(
                    if (isLastPage) stringResource(R.string.onboarding_start)
                    else stringResource(R.string.onboarding_next),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
