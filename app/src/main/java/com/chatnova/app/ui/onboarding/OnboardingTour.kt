package com.chatnova.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatnova.app.ui.components.ChatNovaLogo
import kotlinx.coroutines.launch

private data class TourPage(
    val title: String,
    val body: String,
    val icon: ImageVector?,
)

private val tourPages = listOf(
    TourPage(
        title = "Welcome to ChatNova",
        body = "Post, chat and play with your friends in one place. This short tour shows you around. Swipe to move on.",
        icon = null,
    ),
    TourPage(
        title = "Home and posts",
        body = "Share posts from the Home tab and add #hashtags. See what is trending. Use the search icon to find people and tags.",
        icon = Icons.Filled.Home,
    ),
    TourPage(
        title = "Chats, groups and channels",
        body = "Message your friends one to one. Make a group with several friends, or open channels to follow updates.",
        icon = Icons.Filled.Chat,
    ),
    TourPage(
        title = "Fun Zone and Reels",
        body = "Play quiz games in Fun Zone. Watch short videos in Reels.",
        icon = Icons.Filled.Star,
    ),
    TourPage(
        title = "Scanner and Puzzle",
        body = "Tap the scanner icon on Home to read a QR code with your camera. Open the Puzzle tab to slide the ChatNova logo back into shape.",
        icon = Icons.Filled.QrCodeScanner,
    ),
    TourPage(
        title = "Your settings",
        body = "Change the theme, control who can find you by phone number, and manage blocked users in Settings. You can open this tour again from there.",
        icon = Icons.Filled.Settings,
    ),
)

/**
 * First-launch feature tour. Swipe between pages. Skip closes it at any time,
 * and Get Started on the last page does the same. Shown again from Settings.
 */
@Composable
fun OnboardingTour(onFinish: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { tourPages.size })
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == tourPages.lastIndex

    BackHandler(onBack = onFinish)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onFinish) { Text("Skip") }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { index ->
                val page = tourPages[index]
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier.size(132.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (page.icon == null) {
                            ChatNovaLogo(logoSize = 120.dp)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(120.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = page.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(56.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 28.dp),
                    )
                    Text(
                        text = page.body,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                tourPages.indices.forEach { index ->
                    val selected = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(if (selected) 10.dp else 8.dp)
                            .background(
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            ),
                    )
                }
            }

            Button(
                onClick = {
                    if (isLast) {
                        onFinish()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(if (isLast) "Get Started" else "Next")
            }
        }
    }
}
