package com.raag.music

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Source
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Validates the Firebase/extractor protobuf runtime together without contacting a server. */
@RunWith(AndroidJUnit4::class)
class CloudCacheTest {
    @Test fun metadataCanRoundTripThroughFirestoreOfflineCache() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val app=FirebaseApp.initializeApp(context,FirebaseOptions.Builder()
            .setProjectId("demo-raag-offline-test").setApplicationId("1:123456789:android:0000000000000000")
            .setApiKey("AIzaSyAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA").build(),"offline-test")
        val db=FirebaseFirestore.getInstance(app)
        try {
            Tasks.await(db.disableNetwork(),15,TimeUnit.SECONDS)
            val doc=db.collection("users").document("test-user").collection("library").document("test-song")
            // Offline writes have no server acknowledgement, so read the queued local result.
            doc.set(mapOf("title" to "रात की धुन","liked" to true,"playCount" to 3L,"location" to GeoPoint(28.6,77.2)))
            val snapshot=Tasks.await(doc.get(Source.CACHE),15,TimeUnit.SECONDS)
            assertEquals("रात की धुन",snapshot.getString("title"))
            assertEquals(true,snapshot.getBoolean("liked"))
            assertEquals(3L,snapshot.getLong("playCount"))
            assertEquals(GeoPoint(28.6,77.2),snapshot.getGeoPoint("location"))
        } finally {
            Tasks.await(db.terminate(),15,TimeUnit.SECONDS)
            Tasks.await(db.clearPersistence(),15,TimeUnit.SECONDS)
            app.delete()
        }
    }
}
