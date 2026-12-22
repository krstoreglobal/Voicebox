
package com.vb.voicebox

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun FirestoreGroupsScreen() {
    val repository = remember {
        FirestoreGroupRepository()
    }

    val groups = remember {
        mutableStateListOf<Map<String, String>>()
    }

    var groupName by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    DisposableEffect(repository) {
        val registration = repository.listenToMyGroups(
            onUpdate = { updatedGroups ->
                groups.clear()
                groups.addAll(updatedGroups)
                errorMessage = ""
            },
            onError = { error ->
                errorMessage = error
            }
        )

        if (registration == null) {
            errorMessage = "Please sign in to load your groups."
        }

        onDispose {
            registration?.remove()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp)
    ) {
        Text(
            text = "Your VB Groups",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                groupName = ""
                isPrivate = false
                errorMessage = ""
                showCreateDialog = true
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !creating
        ) {
            Text("+ Create New Group")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Your groups are synchronized with Firestore.",
            style = MaterialTheme.typography.bodySmall
        )

        if (errorMessage.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (groups.isEmpty()) {
            Text("No online groups yet. Create your first group.")
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = groups,
                    key = { it["groupId"] ?: it["name"].orEmpty() }
                ) { group ->
                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = group["name"] ?: "VB Group",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "Visibility: ${
                                    group["visibility"] ?: "public"
                                }"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!creating) {
                    showCreateDialog = false
                }
            },
            title = {
                Text("Create VB Group")
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = {
                            groupName = it
                            errorMessage = ""
                        },
                        label = { Text("Group name") },
                        singleLine = true,
                        enabled = !creating
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        verticalAlignment =
                            androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text("Private group")

                        Spacer(modifier = Modifier.width(12.dp))

                        Switch(
                            checked = isPrivate,
                            onCheckedChange = {
                                isPrivate = it
                            },
                            enabled = !creating
                        )
                    }

                    Text(
                        text = if (isPrivate) {
                            "This group is marked private."
                        } else {
                            "This group is marked public."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (creating) {
                        Spacer(modifier = Modifier.height(12.dp))
                        CircularProgressIndicator()
                    }

                    if (errorMessage.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !creating,
                    onClick = {
                        val cleanName = groupName.trim()

                        when {
                            cleanName.isEmpty() -> {
                                errorMessage = "Enter a group name."
                            }

                            cleanName.length > 80 -> {
                                errorMessage = "Group name is too long."
                            }

                            else -> {
                                creating = true
                                errorMessage = ""

                                repository.createGroup(
                                    groupName = cleanName,
                                    isPrivate = isPrivate
                                ) { success, result ->

                                    creating = false

                                    if (success) {
                                        showCreateDialog = false
                                        groupName = ""
                                        errorMessage = ""
                                    } else {
                                        errorMessage =
                                            result ?: "Group creation failed."
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !creating,
                    onClick = {
                        showCreateDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
