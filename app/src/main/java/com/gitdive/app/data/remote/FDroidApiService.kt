package com.gitdive.app.data.remote

import com.gitdive.app.data.model.FDroidPackageResponse
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Streaming

interface FDroidApiService {

    /** Package version metadata from F-Droid API v1. */
    @GET("api/v1/packages/{packageName}")
    suspend fun getPackage(
        @Path("packageName") packageName: String
    ): FDroidPackageResponse

    /** Full F-Droid repository index v2 (streamed to keep memory bounded). */
    @Streaming
    @GET("repo/index-v2.json")
    suspend fun getIndexV2(): ResponseBody
}
