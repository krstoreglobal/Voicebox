
# VB Firestore Security Testing

This folder is for developing and testing VB Firestore security rules.

## Safety

- Production Firestore rules must remain deny-all until testing passes.
- Never use production data for emulator tests.
- Never put passwords, private keys, or service account credentials here.

## Test plan

1. Unauthenticated users cannot read or write protected data.
2. Authenticated users can create a group with themselves as admin.
3. Other users cannot read private group data.
4. Only authorized users can create invitations.
5. Valid invitations allow users to join.
6. Invalid or inactive invitations are rejected.
7. Only group members can read or send messages.
8. Users cannot access another user's group list.

## Status

Tests are not yet implemented or passed.
