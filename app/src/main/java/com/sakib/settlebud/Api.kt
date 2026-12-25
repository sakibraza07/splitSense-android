package com.sakib.settlebud

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.math.BigDecimal
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

data class ForgotRequest(val email: String)
data class ResetRequest(val email: String, val code: String, val newPassword: String)
data class LoginRequest(val email: String, val password: String)
data class RegisterRequest(val name: String, val email: String, val password: String)
data class AuthResponse(val token: String, val userId: Long, val name: String, val email: String)
data class ErrorResponse(val error: String?)
data class Member(val id: Long, val name: String, val upiId: String? = null, val deleted: Boolean = false)
data class Group(val id: Long, val name: String, val members: List<Member>, val createdBy: Member? = null)
data class CreateGroupRequest(val name: String)
data class UpiRequest(val upiId: String)
data class Expense(val id: Long, val description: String, val amount: BigDecimal, val paidBy: Member)
data class CreateExpenseRequest(
    val groupId: Long,
    val description: String,
    val amount: BigDecimal,
    val paidById: Long,
    val participantIds: List<Long>? = null
)
data class PaymentUser(val id: Long, val name: String)
data class PaymentItem(
    val id: Long,
    val fromUser: PaymentUser,
    val toUser: PaymentUser,
    val amount: BigDecimal,
    val paidAt: String
)
data class Balance(val userId: Long, val userName: String, val netBalance: BigDecimal)
data class CreatePaymentRequest(val groupId: Long, val fromUserId: Long, val toUserId: Long, val amount: BigDecimal)
data class Payment(val id: Long)
data class InviteCode(val code: String)
data class JoinGroupRequest(val code: String)
data class DeleteAccountRequest(val password: String)

data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)

interface ApiService {
    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("api/auth/forgot")
    suspend fun forgotPassword(@Body body: ForgotRequest): retrofit2.Response<Unit>

    @POST("api/auth/reset")
    suspend fun resetPassword(@Body body: ResetRequest): retrofit2.Response<Unit>

    @GET("health")
    suspend fun health(): okhttp3.ResponseBody

    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @PUT("api/users/me/upi")
    suspend fun saveUpi(@Body body: UpiRequest): Member

    @POST("api/users/me/delete")
    suspend fun deleteAccount(@Body body: DeleteAccountRequest): retrofit2.Response<Unit>

    @POST("api/users/me/password")
    suspend fun changePassword(@Body body: ChangePasswordRequest): retrofit2.Response<Unit>
    @POST("api/payments")
    suspend fun createPayment(@Body body: CreatePaymentRequest): Payment

    @GET("api/groups")
    suspend fun getGroups(): List<Group>

    @POST("api/groups")
    suspend fun createGroup(@Body body: CreateGroupRequest): Group

    @GET("api/groups/{id}")
    suspend fun getGroup(@Path("id") id: Long): Group

    @DELETE("api/groups/{id}")
    suspend fun deleteGroup(@Path("id") id: Long): retrofit2.Response<Unit>

    @GET("api/groups/{id}/invite")
    suspend fun getInvite(@Path("id") id: Long): InviteCode

    @POST("api/groups/join")
    suspend fun joinGroup(@Body body: JoinGroupRequest): Group

    @GET("api/expenses/group/{id}")
    suspend fun getExpenses(@Path("id") id: Long): List<Expense>

    @GET("api/expenses/group/{id}/balances")
    suspend fun getBalances(@Path("id") id: Long): List<Balance>

    @POST("api/expenses")
    suspend fun createExpense(@Body body: CreateExpenseRequest): Expense

    @DELETE("api/expenses/{id}")
    suspend fun deleteExpense(@Path("id") id: Long): retrofit2.Response<Unit>

    @GET("api/payments/group/{groupId}")
    suspend fun getPayments(@Path("groupId") groupId: Long): List<PaymentItem>
    @PUT("api/users/me/avatar")
    suspend fun uploadAvatar(@Body body: RequestBody): retrofit2.Response<Unit>

    @GET("api/users/me/avatar")
    suspend fun getAvatar(): retrofit2.Response<okhttp3.ResponseBody>

    @DELETE("api/users/me/avatar")
    suspend fun deleteAvatar(): retrofit2.Response<Unit>

    @GET("api/users/{id}/avatar")
    suspend fun getUserAvatar(@Path("id") id: Long): retrofit2.Response<okhttp3.ResponseBody>
}


object Api {
    var token: String? = null

    // adds the token to every request before it's sent
    private val authInterceptor = Interceptor { chain ->
        val request = chain.request().newBuilder()
        token?.let { request.header("Authorization", "Bearer $it") }
        chain.proceed(request.build())
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(90, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .addInterceptor(authInterceptor)
        .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.NONE })
        .build()

    val service: ApiService = Retrofit.Builder()
        .baseUrl("https://splitsense-cnq8.onrender.com/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(ApiService::class.java)
}