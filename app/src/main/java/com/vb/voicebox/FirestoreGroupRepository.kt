
package com.vb.voicebox

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class FirestoreGroupRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private fun currentUid(): String? {
        return auth.currentUser?.uid
    }

    // CREATE A NEW GROUP
    fun createGroup(
        groupName: String,
        isPrivate: Boolean,
        onResult: (Boolean, String?) -> Unit
    ) {
        val uid = currentUid()

        if (uid == null) {
            onResult(false, "Please sign in first.")
            return
        }

        val name = groupName.trim()

        if (name.isEmpty()) {
            onResult(false, "Enter a group name.")
            return
        }

        val groupRef = db.collection("groups").document()

        val groupData = hashMapOf<String, Any>(
            "name" to name,
            "createdBy" to uid,
            "visibility" to if (isPrivate) "private" else "public",
            "createdAt" to FieldValue.serverTimestamp()
        )

        val memberData = hashMapOf<String, Any>(
            "uid" to uid,
            "role" to "admin",
            "joinedAt" to FieldValue.serverTimestamp()
        )

        val userGroupData = hashMapOf<String, Any>(
            "groupId" to groupRef.id,
            "name" to name,
            "visibility" to if (isPrivate) "private" else "public"
        )

        db.runBatch { batch ->

            batch.set(groupRef, groupData)

            batch.set(
                groupRef.collection("members").document(uid),
                memberData
            )

            batch.set(
                db.collection("users")
                    .document(uid)
                    .collection("groups")
                    .document(groupRef.id),
                userGroupData
            )

        }.addOnSuccessListener {
            onResult(true, groupRef.id)
        }.addOnFailureListener { error ->
            onResult(false, error.localizedMessage)
        }
    }

    // LISTEN TO MY GROUPS IN REAL TIME
    fun listenToMyGroups(
        onUpdate: (List<Map<String, String>>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration? {

        val uid = currentUid() ?: return null

        return db.collection("users")
            .document(uid)
            .collection("groups")
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    onError(
                        error.localizedMessage ?: "Could not load groups."
                    )
                    return@addSnapshotListener
                }

                if (snapshot == null) return@addSnapshotListener

                val groups = snapshot.documents.map { document ->

                    mapOf(
                        "groupId" to document.id,
                        "name" to (document.getString("name") ?: ""),
                        "visibility" to (
                            document.getString("visibility") ?: "public"
                        )
                    )
                }

                onUpdate(groups)
            }
    }

    // LISTEN TO GROUP MESSAGES IN REAL TIME
    fun listenToGroupMessages(
        groupId: String,
        onUpdate: (List<Map<String, Any>>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {

        return db.collection("groups")
            .document(groupId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    onError(
                        error.localizedMessage ?: "Could not load messages."
                    )
                    return@addSnapshotListener
                }

                if (snapshot == null) return@addSnapshotListener

                val messages = snapshot.documents.mapNotNull {
                    it.data
                }

                onUpdate(messages)
            }
    }

    // SEND A GROUP MESSAGE
    fun sendMessage(
        groupId: String,
        message: String,
        onResult: (Boolean, String?) -> Unit
    ) {

        val uid = currentUid()

        if (uid == null) {
            onResult(false, "Please sign in first.")
            return
        }

        val content = message.trim()

        if (content.isEmpty()) {
            onResult(false, "Message cannot be empty.")
            return
        }

        val messageData = hashMapOf<String, Any>(
            "senderUid" to uid,
            "text" to content,
            "createdAt" to FieldValue.serverTimestamp()
        )

        db.collection("groups")
            .document(groupId)
            .collection("messages")
            .add(messageData)
            .addOnSuccessListener {
                onResult(true, null)
            }
            .addOnFailureListener { error ->
                onResult(false, error.localizedMessage)
            }
    }
}
