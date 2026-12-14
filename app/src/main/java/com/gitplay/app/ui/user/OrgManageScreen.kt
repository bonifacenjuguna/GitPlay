package com.gitplay.app.ui.user

import androidx.compose.runtime.Composable
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.OrgManageViewModel

/**
 * The stand-alone management screen (deep links and the old route). Inside an organization Space the same content
 * lives in the People tab; see [OrgManageContent].
 */
@Composable
fun OrgManageScreen(vm: OrgManageViewModel, actions: Actions) {
    OrgManageContent(vm = vm, actions = actions)
}
