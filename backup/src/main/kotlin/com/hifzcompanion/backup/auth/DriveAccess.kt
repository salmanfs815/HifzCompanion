package com.hifzcompanion.backup.auth

import android.content.Context

/** A Google Drive access token for background backups, without the user ([GoogleAuthManager]). */
interface DriveAccess {
    /** Throws [com.hifzcompanion.backup.DriveSignInRequiredException] when the user has to sign in again. */
    suspend fun requestDriveAuthorization(activityContext: Context): String
}
