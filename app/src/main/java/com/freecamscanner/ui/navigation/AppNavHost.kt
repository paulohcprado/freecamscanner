package com.freecamscanner.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.freecamscanner.ui.camera.CameraScreen
import com.freecamscanner.ui.crop.CropEditorScreen
import com.freecamscanner.ui.help.HelpScreen
import com.freecamscanner.ui.home.HomeScreen
import com.freecamscanner.ui.studio.StudioReviewScreen

object Routes {
    const val HOME = "home"
    const val CAMERA = "camera?docId={docId}"
    const val CROP = "crop/{pageId}?openStudio={openStudio}"
    const val STUDIO = "studio/{docId}"
    const val HELP = "help"

    fun camera(docId: Long? = null) = "camera?docId=${docId ?: -1L}"
    fun crop(pageId: Long, openStudio: Boolean) = "crop/$pageId?openStudio=$openStudio"
    fun studio(docId: Long) = "studio/$docId"
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenCamera = { navController.navigate(Routes.camera()) },
                onOpenDocument = { docId -> navController.navigate(Routes.studio(docId)) },
                onOpenHelp = { navController.navigate(Routes.HELP) },
            )
        }
        composable(
            route = Routes.CAMERA,
            arguments = listOf(navArgument("docId") { type = NavType.LongType; defaultValue = -1L }),
        ) { entry ->
            val raw = entry.arguments?.getLong("docId") ?: -1L
            val existingDocId = raw.takeIf { it > 0L }
            CameraScreen(
                existingDocumentId = existingDocId,
                onClose = { navController.popBackStack() },
                onSingleCaptured = { _, pageId ->
                    navController.navigate(Routes.crop(pageId, openStudio = existingDocId == null)) {
                        popUpTo(Routes.HOME)
                    }
                },
                onBatchFinished = { docId ->
                    if (existingDocId != null) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(Routes.studio(docId)) {
                            popUpTo(Routes.HOME)
                        }
                    }
                },
            )
        }
        composable(
            route = Routes.CROP,
            arguments = listOf(
                navArgument("pageId") { type = NavType.LongType },
                navArgument("openStudio") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            val pageId = entry.arguments?.getLong("pageId") ?: return@composable
            val openStudio = entry.arguments?.getBoolean("openStudio") ?: false
            CropEditorScreen(
                pageId = pageId,
                isNewDraft = openStudio,
                onBack = { navController.popBackStack() },
                onDone = { docId ->
                    if (openStudio) {
                        navController.navigate(Routes.studio(docId)) { popUpTo(Routes.HOME) }
                    } else {
                        navController.popBackStack()
                    }
                },
            )
        }
        composable(
            route = Routes.STUDIO,
            arguments = listOf(navArgument("docId") { type = NavType.LongType }),
        ) { entry ->
            val docId = entry.arguments?.getLong("docId") ?: return@composable
            StudioReviewScreen(
                documentId = docId,
                onBack = { navController.popBackStack() },
                onEditCrop = { pageId -> navController.navigate(Routes.crop(pageId, openStudio = false)) },
                onAddFromCamera = { navController.navigate(Routes.camera(docId)) },
            )
        }
        composable(Routes.HELP) {
            HelpScreen(onBack = { navController.popBackStack() })
        }
    }
}