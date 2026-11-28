package com.example.lambda_aaa.model

import androidx.compose.runtime.mutableStateListOf
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

class ImageRepository {

    private val images = mutableStateListOf<Photo>()
    private val firebaseDb = Firebase.firestore
    private val imagesCollection = firebaseDb.collection("images")

    fun getImages(onResult: (Boolean, String?) -> Unit) {
        imagesCollection.get().addOnSuccessListener { imageDocuments ->
            if (!imageDocuments.isEmpty) {
                images.addAll(imageDocuments.toObjects(Photo::class.java))
                onResult(true, null)
            }
        }
            .addOnFailureListener { e -> onResult(false, e.message) }
    }

    fun uploadImage(image: Photo, onResult: (Boolean, String?) -> Unit) {
        imagesCollection.add(image)
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e-> onResult(false, e.message) }
    }

    fun deleteImage(image: Photo, onResult: (Boolean, String?) -> Unit) {
        imagesCollection.document(image.imageId).delete()
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e-> onResult(false, e.message) }
    }
}