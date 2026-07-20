package com.snotes.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.snotes.app.ui.screens.EditorScreen
import com.snotes.app.ui.screens.NotesListScreen
import com.snotes.app.ui.screens.SettingsScreen
import com.snotes.app.ui.screens.TrashScreen

object Routes {
    const val LIST = "list"
    const val EDITOR = "editor"
    const val TRASH = "trash"
    const val SETTINGS = "settings"
    const val ARG_NOTE_ID = "noteId"
}

@Composable
fun SnotesNavHost() {
    val nav = rememberNavController()

    NavHost(navController = nav, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            NotesListScreen(
                onOpenNote = { id -> nav.navigate("${Routes.EDITOR}/$id") },
                onAddNote = { nav.navigate("${Routes.EDITOR}/0") },
                onOpenTrash = { nav.navigate(Routes.TRASH) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) }
            )
        }
        composable(
            route = "${Routes.EDITOR}/{${Routes.ARG_NOTE_ID}}",
            arguments = listOf(navArgument(Routes.ARG_NOTE_ID) { type = NavType.LongType })
        ) { entry ->
            val noteId = entry.arguments?.getLong(Routes.ARG_NOTE_ID) ?: 0L
            EditorScreen(
                noteId = noteId,
                onDone = { nav.popBackStack() }
            )
        }
        composable(Routes.TRASH) {
            TrashScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { nav.popBackStack() })
        }
    }
}
