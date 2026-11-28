package com.example.lambda_aaa.model

import com.google.firebase.firestore.DocumentId

class Photo(
    val url: String = "",
    @DocumentId val imageId: String = "",
)