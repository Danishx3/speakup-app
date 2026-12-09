package com.speakup.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.speakup.app.R
import com.speakup.app.domain.repository.AuthRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.ui.screens.auth.AuthScreen
import com.speakup.app.ui.screens.feedback.FeedbackReportScreen
import com.speakup.app.ui.screens.freetalk.FreeTalkScreen
import com.speakup.app.ui.screens.home.HomeScreen
import com.speakup.app.ui.screens.levelmap.LevelMapScreen
import com.speakup.app.ui.screens.onboarding.OnboardingScreen
import com.speakup.app.ui.screens.placement.PlacementTestScreen
import com.speakup.app.ui.screens.progress.ProgressScreen
import com.speakup.app.ui.screens.review.ReviewCardsScreen
import com.speakup.app.ui.screens.session.LessonSessionScreen
import com.speakup.app.ui.screens.settings.ProfileSettingsScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed class SpeakUpRoute(val route: String) {
    data object Onboarding : SpeakUpRoute("onboarding")
    data object Auth : SpeakUpRoute("auth")
    data object Placement : SpeakUpRoute("placement")
    data object Home : SpeakUpRoute("home")
    data object LevelMap : SpeakUpRoute("level_map")
    data object LessonSession : SpeakUpRoute("session/{unitId}") {
        fun createRoute(unitId: String): String = "session/$unitId"
    }
    data object FeedbackReport : SpeakUpRoute("feedback/{sessionId}") {
        fun createRoute(sessionId: String): String = "feedback/$sessionId"
    }
    data object Review : SpeakUpRoute("review")
    data object FreeTalk : SpeakUpRoute("free_talk")
    data object Progress : SpeakUpRoute("progress")
    data object Settings : SpeakUpRoute("settings")
}

private data class BottomTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomTab(SpeakUpRoute.Home.route, R.string.nav_home, Icons.Rounded.Home),
    BottomTab(SpeakUpRoute.LevelMap.route, R.string.nav_lessons, Icons.Rounded.Map),
    BottomTab(SpeakUpRoute.Review.route, R.string.nav_review, Icons.Rounded.Replay),
    BottomTab(SpeakUpRoute.Progress.route, R.string.nav_progress, Icons.AutoMirrored.Rounded.ShowChart),
    BottomTab(SpeakUpRoute.Settings.route, R.string.nav_profile, Icons.Rounded.Person)
)

sealed interface AppStartState {
    data object Loading : AppStartState
    data class Ready(val startRoute: String) : AppStartState
}

@HiltViewModel
class AppEntryViewModel @Inject constructor(
    authRepository: AuthRepository,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val startState: StateFlow<AppStartState> = combine(
        authRepository.isSignedIn,
        preferencesRepository.userProfile
    ) { signedIn, profile ->
        val route = when {
            !profile.hasCompletedOnboarding -> SpeakUpRoute.Onboarding.route
            !signedIn -> SpeakUpRoute.Auth.route
            else -> SpeakUpRoute.Home.route
        }
        AppStartState.Ready(route)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppStartState.Loading
    )
}

@Composable
fun SpeakUpNavHost(
    entryViewModel: AppEntryViewModel = hiltViewModel()
) {
    val startState by entryViewModel.startState.collectAsStateWithLifecycle()

    when (val state = startState) {
        AppStartState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is AppStartState.Ready -> {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = backStackEntry?.destination
            val showBottomBar = bottomTabs.any { tab ->
                currentDestination?.hierarchy?.any { it.route == tab.route } == true
            }

            Scaffold(
                bottomBar = {
                    if (showBottomBar) {
                        NavigationBar {
                            bottomTabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(tab.icon, contentDescription = null) },
                                    label = { Text(stringResource(tab.labelRes)) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = state.startRoute,
                    modifier = Modifier.padding(innerPadding)
                ) {
                    composable(SpeakUpRoute.Onboarding.route) {
                        OnboardingScreen(
                            onFinished = {
                                navController.navigate(SpeakUpRoute.Auth.route) {
                                    popUpTo(SpeakUpRoute.Onboarding.route) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(SpeakUpRoute.Auth.route) {
                        AuthScreen(
                            onAuthenticated = {
                                navController.navigate(SpeakUpRoute.Home.route) {
                                    popUpTo(SpeakUpRoute.Auth.route) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(SpeakUpRoute.Placement.route) {
                        PlacementTestScreen(
                            onBack = { navController.popBackStack() },
                            onCompleted = {
                                navController.navigate(SpeakUpRoute.LevelMap.route) {
                                    popUpTo(SpeakUpRoute.Home.route)
                                }
                            }
                        )
                    }

                    composable(SpeakUpRoute.Home.route) {
                        HomeScreen(
                            onStartLesson = { unitId ->
                                navController.navigate(SpeakUpRoute.LessonSession.createRoute(unitId))
                            },
                            onOpenReview = {
                                navController.navigate(SpeakUpRoute.Review.route) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenFreeTalk = {
                                navController.navigate(SpeakUpRoute.FreeTalk.route)
                            },
                            onOpenPlacement = {
                                navController.navigate(SpeakUpRoute.Placement.route)
                            }
                        )
                    }

                    composable(SpeakUpRoute.LevelMap.route) {
                        LevelMapScreen(
                            onStartUnit = { unitId ->
                                navController.navigate(SpeakUpRoute.LessonSession.createRoute(unitId))
                            }
                        )
                    }

                    composable(
                        route = SpeakUpRoute.LessonSession.route,
                        arguments = listOf(navArgument("unitId") { type = NavType.StringType })
                    ) {
                        LessonSessionScreen(
                            onBack = { navController.popBackStack() },
                            onOpenFeedbackReport = { sessionId ->
                                navController.navigate(SpeakUpRoute.FeedbackReport.createRoute(sessionId))
                            },
                            onSessionFinished = {
                                navController.popBackStack(SpeakUpRoute.Home.route, inclusive = false)
                            }
                        )
                    }

                    composable(
                        route = SpeakUpRoute.FeedbackReport.route,
                        arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
                    ) {
                        FeedbackReportScreen(
                            onBack = { navController.popBackStack() },
                            onOpenReviewCards = {
                                navController.navigate(SpeakUpRoute.Review.route) {
                                    popUpTo(SpeakUpRoute.Home.route)
                                }
                            }
                        )
                    }

                    composable(SpeakUpRoute.Review.route) {
                        ReviewCardsScreen()
                    }

                    composable(SpeakUpRoute.FreeTalk.route) {
                        FreeTalkScreen(onBack = { navController.popBackStack() })
                    }

                    composable(SpeakUpRoute.Progress.route) {
                        ProgressScreen()
                    }

                    composable(SpeakUpRoute.Settings.route) {
                        ProfileSettingsScreen(
                            onSignedOut = {
                                navController.navigate(SpeakUpRoute.Auth.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
