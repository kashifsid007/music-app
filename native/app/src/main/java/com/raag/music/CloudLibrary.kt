package com.raag.music

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/** Song metadata only. Audio and device-local document URIs never go to Firestore. */
object CloudLibrary {
    fun initialize(context: Context) {
        if(configured && FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context,FirebaseOptions.Builder().setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID).setApiKey(BuildConfig.FIREBASE_API_KEY).build())
        }
    }
    val configured get()=BuildConfig.FIREBASE_APP_ID.isNotBlank() && BuildConfig.FIREBASE_PROJECT_ID.isNotBlank() && BuildConfig.FIREBASE_API_KEY.isNotBlank()
    val auth: FirebaseAuth get()=FirebaseAuth.getInstance()
    private val db get()=FirebaseFirestore.getInstance()
    private fun library(uid: String)=db.collection("users").document(uid).collection("library")
    fun listen(uid: String,onChange:(List<Track>,List<Pair<String,Long>>)->Unit,onError:()->Unit): ListenerRegistration =
        library(uid).addSnapshotListener { snapshot,error ->
            if(error!=null) {onError();return@addSnapshotListener}
            if(snapshot==null)return@addSnapshotListener
            val tracks=mutableListOf<Track>();val deleted=mutableListOf<Pair<String,Long>>()
            snapshot.documents.forEach { doc ->
                val url=doc.getString("url")?:return@forEach
                if(doc.getBoolean("deleted")==true) deleted.add(url to (doc.getLong("updatedAt")?:0))
                else tracks.add(Track(url,doc.getString("title").orEmpty(),doc.getString("artist").orEmpty(),
                    doc.getString("collection").orEmpty(),doc.getBoolean("liked")==true,doc.getString("artwork").orEmpty(),
                    doc.getLong("lastPlayedAt")?:0,doc.getLong("playCount")?:0,doc.getLong("updatedAt")?:0))
            }
            onChange(tracks,deleted)
        }
    fun saveChanges(uid: String,before: List<Track>,after: List<Track>,onError:()->Unit) {
        val old=before.associateBy {it.url};val next=after.associateBy {it.url}
        after.filter { !it.local && old[it.url]!=it }.forEach { t ->
            library(uid).document(trackId(t.url)).set(mapOf("url" to t.url,"title" to t.title,"artist" to t.artist,
                "collection" to t.collection,"liked" to t.liked,"artwork" to t.artwork,"lastPlayedAt" to t.lastPlayedAt,
                "playCount" to t.playCount,"updatedAt" to t.updatedAt,"deleted" to false)).addOnFailureListener {onError()}
        }
        before.filter { !it.local && !next.containsKey(it.url) }.forEach { t ->
            library(uid).document(trackId(t.url)).set(mapOf("url" to t.url,"deleted" to true,"updatedAt" to System.currentTimeMillis()))
                .addOnFailureListener {onError()}
        }
    }
    fun listenSearches(uid: String,onChange:(List<String>)->Unit): ListenerRegistration =
        db.collection("users").document(uid).collection("state").document("searches").addSnapshotListener {doc,_ ->
            @Suppress("UNCHECKED_CAST")
            (doc?.get("queries") as? List<String>)?.let(onChange)
        }
    fun saveSearches(uid: String,queries: List<String>) {
        db.collection("users").document(uid).collection("state").document("searches").set(mapOf("queries" to queries.take(12)))
    }
}
