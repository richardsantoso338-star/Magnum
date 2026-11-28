package com.simplecrm.portal.domain

import com.simplecrm.portal.data.local.PaymentStatus
import com.simplecrm.portal.data.local.TransactionStatus

sealed class PortalResult<out T> {
    data class Success<T>(val data: T) : PortalResult<T>()
    data class Error(val message: String, val isRateLimited: Boolean = false) : PortalResult<Nothing>()
    data class Unauthorized(val message: String = "Sesi Anda telah berakhir. Silakan login kembali.") : PortalResult<Nothing>()
}

data class AuthenticatedCustomer(
    val userId: Long,
    val customerId: Long,
    val companyId: Long,
    val email: String,
    val fullName: String,
    val phone: String,
    val address: String,
    val role: String,
    val status: String,
    val registeredAt: Long
)

data class CompanyInfo(
    val id: Long,
    val name: String,
    val logoKey: String,
    val email: String,
    val phone: String,
    val address: String,
    val operatingHours: String,
    val latestAnnouncement: String,
    val announcementUpdatedAt: Long
)

data class StoreProduct(
    val id: Long,
    val sku: String,
    val name: String,
    val flavorVariant: String,
    val category: String,
    val packageSize: String,
    val description: String,
    val imageKey: String,
    val unitPrice: Double,
    val stock: Int,
    val isFeatured: Boolean,
    val promoActive: Boolean,
    val promoDiscountPercent: Int,
    val promoLabel: String,
    val isActive: Boolean,
    val createdAt: Long,
    val totalSoldCount: Int = 0
) {
    val isInStock: Boolean get() = stock > 0
    val hasValidPromo: Boolean get() = promoActive && promoDiscountPercent in 1..90
    val effectiveUnitPrice: Double
        get() = if (hasValidPromo) {
            kotlin.math.round(unitPrice * (100 - promoDiscountPercent) / 100.0)
        } else {
            unitPrice
        }
    val unitDiscountAmount: Double get() = (unitPrice - effectiveUnitPrice).coerceAtLeast(0.0)
}

data class CartItemDetail(
    val product: StoreProduct,
    val quantity: Int
) {
    val lineSubtotal: Double get() = product.unitPrice * quantity
    val lineDiscount: Double get() = product.unitDiscountAmount * quantity
    val lineEffectiveTotal: Double get() = product.effectiveUnitPrice * quantity
}

data class CheckoutLineRequest(
    val productId: Long,
    val quantity: Int
)

data class CheckoutFormRequest(
    val fullName: String,
    val email: String,
    val phone: String,
    val province: String,
    val city: String,
    val district: String,
    val postalCode: String,
    val fullAddress: String,
    val notes: String,
    val lines: List<CheckoutLineRequest>,
    val clearCartOnSuccess: Boolean
)

data class StoreOrderRecord(
    val id: Long,
    val orderNumber: String,
    val orderDate: Long,
    val customerId: Long,
    val customerName: String,
    val customerEmail: String,
    val customerPhone: String,
    val shippingProvince: String,
    val shippingCity: String,
    val shippingDistrict: String,
    val shippingPostalCode: String,
    val shippingAddress: String,
    val shippingTrackingInfo: String?,
    val customerNotes: String?,
    val subtotalAmount: Double,
    val shippingCost: Double,
    val discountAmount: Double,
    val totalAmount: Double,
    val paymentMethod: String,
    val paymentStatus: PaymentStatus,
    val paymentReference: String?,
    val paymentDeadlineEpochMs: Long,
    val paidAtEpochMs: Long?,
    val orderStatus: TransactionStatus,
    val items: List<PortalTransactionItem>
) {
    val isPaymentVerified: Boolean get() = paymentStatus == PaymentStatus.PAID
}

data class PaymentGatewayStatusInfo(
    val providerName: String,
    val isConfigured: Boolean,
    val availableMethods: List<String>,
    val statusNotice: String
)

data class PortalTransactionItem(
    val id: Long,
    val productId: Long,
    val productName: String,
    val quantity: Int,
    val unitPrice: Double,
    val lineTotal: Double
)

data class PortalTransactionSummary(
    val id: Long,
    val transactionNumber: String,
    val transactionDate: Long,
    val primaryProductName: String,
    val additionalItemsCount: Int,
    val totalQuantity: Int,
    val totalAmount: Double,
    val status: TransactionStatus,
    val paymentStatus: PaymentStatus = PaymentStatus.UNPAID
)

data class PortalTransactionDetail(
    val id: Long,
    val transactionNumber: String,
    val transactionDate: Long,
    val subtotalAmount: Double = 0.0,
    val shippingCost: Double = 0.0,
    val discountAmount: Double = 0.0,
    val totalAmount: Double,
    val status: TransactionStatus,
    val paymentStatus: PaymentStatus = PaymentStatus.UNPAID,
    val paymentMethod: String = "",
    val shippingAddress: String = "",
    val shippingTrackingInfo: String? = null,
    val customerNotes: String?,
    val items: List<PortalTransactionItem>
)

enum class DateRangeFilter(val label: String) {
    ALL("Semua Tanggal"),
    LAST_7_DAYS("7 Hari Terakhir"),
    LAST_30_DAYS("30 Hari Terakhir"),
    LAST_90_DAYS("90 Hari Terakhir")
}

data class TransactionQueryFilter(
    val searchQuery: String = "",
    val status: TransactionStatus? = null,
    val dateRange: DateRangeFilter = DateRangeFilter.ALL,
    val customStartEpochMs: Long? = null,
    val customEndEpochMs: Long? = null,
    val sortAscending: Boolean = false,
    val page: Int = 1,
    val pageSize: Int = 6
)

data class PaginatedTransactions(
    val items: List<PortalTransactionSummary>,
    val totalFilteredCount: Int,
    val totalAllCount: Int,
    val currentPage: Int,
    val totalPages: Int
)

data class PortalNotification(
    val id: Long,
    val eventType: String,
    val title: String,
    val message: String,
    val targetRoute: String,
    val referenceId: Long?,
    val isRead: Boolean,
    val createdAt: Long
)

data class PortalSupportMessage(
    val id: Long,
    val senderName: String,
    val senderEmail: String,
    val category: String,
    val subject: String,
    val message: String,
    val status: String,
    val createdAt: Long
)

data class SimulatedResetMail(
    val recipientEmailMasked: String,
    val token: String,
    val expiresAtEpochMs: Long
)

data class HomeDashboardData(
    val customer: AuthenticatedCustomer,
    val company: CompanyInfo,
    val totalTransactionsCount: Int,
    val latestTransaction: PortalTransactionSummary?,
    val recentNotifications: List<PortalNotification>,
    val unreadNotificationsCount: Int
)

sealed class AuthorizedSessionUser {
    abstract val userId: Long
    abstract val companyId: Long
    abstract val identifier: String
    abstract val role: String

    data class Customer(val profile: AuthenticatedCustomer) : AuthorizedSessionUser() {
        override val userId: Long get() = profile.userId
        override val companyId: Long get() = profile.companyId
        override val identifier: String get() = profile.email
        override val role: String get() = profile.role
    }

    data class InternalStaff(
        override val userId: Long,
        override val companyId: Long,
        override val identifier: String,
        override val role: String
    ) : AuthorizedSessionUser()

    data class Admin(
        override val userId: Long,
        override val companyId: Long,
        override val identifier: String,
        override val role: String
    ) : AuthorizedSessionUser()
}

data class StaffUserCustomerRecord(
    val userId: Long,
    val customerId: Long?,
    val identifier: String,
    val fullName: String,
    val phone: String,
    val address: String,
    val role: String,
    val status: String,
    val createdAt: Long
)

data class StaffTransactionRecord(
    val id: Long,
    val customerId: Long,
    val customerName: String,
    val customerEmail: String,
    val customerPhone: String,
    val transactionNumber: String,
    val transactionDate: Long,
    val subtotalAmount: Double,
    val shippingCost: Double,
    val discountAmount: Double,
    val totalAmount: Double,
    val status: TransactionStatus,
    val paymentStatus: PaymentStatus,
    val paymentMethod: String,
    val paymentReference: String?,
    val shippingAddressSummary: String,
    val shippingTrackingInfo: String?,
    val customerNotes: String?,
    val internalNotes: String?,
    val items: List<PortalTransactionItem>
)

data class StaffSupportTicketRecord(
    val id: Long,
    val customerId: Long,
    val senderName: String,
    val senderEmail: String,
    val category: String,
    val subject: String,
    val message: String,
    val status: String,
    val createdAt: Long
)

data class ProductCatalogItem(
    val id: Long,
    val sku: String,
    val name: String,
    val unitPrice: Double,
    val stock: Int = 0
)
