
package com.vb.voicebox

import java.util.UUID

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
    // The creator automatically becomes the admin.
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

        val visibility = if (isPrivate) "private" else "public"

        val groupData = hashMapOf<String, Any>(
            "name" to name,
            "createdBy" to uid,
            "visibility" to visibility,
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
            "visibility" to visibility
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

    // CREATE A GROUP INVITATION CODE
    // Only an existing group admin can create a code.
    fun createInviteCode(
        groupId: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val uid = currentUid()

        if (uid == null) {
            onResult(false, "Please sign in first.")
            return
        }

        val code = UUID.randomUUID()
            .toString()
            .replace("-", "")
            .take(16)
            .uppercase()

        val memberRef = db.collection("groups")
            .document(groupId)
            .collection("members")
            .document(uid)

        val inviteRef = db.collection("groupInvites")
            .document(code)

        db.runTransaction { transaction ->

            val member = transaction.get(memberRef)

            if (!member.exists() ||
                member.getString("role") != "admin"
            ) {
                throw IllegalStateException(
                    "Only group admins can create invitations."
                )
            }

            transaction.set(
                inviteRef,
                mapOf(
                    "groupId" to groupId,
                    "createdBy" to uid,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            code

        }.addOnSuccessListener { invitationCode ->
            onResult(true, invitationCode)
        }.addOnFailureListener { error ->
            onResult(false, error.localizedMessage)
        }
    }

    // JOIN A GROUP USING AN INVITATION CODE
    fun joinGroupByInviteCode(
        invitationCode: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val uid = currentUid()

        if (uid == null) {
            onResult(false, "Please sign in first.")
            return
        }

        val code = invitationCode.trim().uppercase()

        if (code.isEmpty()) {
            onResult(false, "Enter an invitation code.")
            return
        }

        val inviteRef = db.collection("groupInvites")
            .document(code)

        db.runTransaction { transaction ->

            val invite = transaction.get(inviteRef)

            if (!invite.exists() ||
                invite.getBoolean("active") != true
            ) {
                throw IllegalStateException(
                    "Invalid or inactive invitation code."
                )
            }

            val groupId = invite.getString("groupId")
                ?: throw IllegalStateException(
                    "This invitation is invalid."
                )

            val groupRef = db.collection("groups")
                .document(groupId)

            val group = transaction.get(groupRef)

            if (!group.exists()) {
                throw IllegalStateException(
                    "This group no longer exists."
                )
            }

            val memberRef = groupRef.collection("members")
                .document(uid)

            val existingMember = transaction.get(memberRef)

            val groupName = group.getString("name") ?: "VB Group"
            val visibility = group.getString("visibility") ?: "private"

            val userGroupRef = db.collection("users")
                .document(uid)
                .collection("groups")
                .document(groupId)

            if (!existingMember.exists()) {
                transaction.set(
                    memberRef,
                    mapOf(
                        "uid" to uid,
                        "role" to "member",
                        "inviteCode" to code,
                        "joinedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            transaction.set(
                userGroupRef,
                mapOf(
                    "groupId" to groupId,
                    "name" to groupName,
                    "visibility" to visibility
                )
            )

            groupId

        }.addOnSuccessListener { groupId ->
            onResult(true, groupId)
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
