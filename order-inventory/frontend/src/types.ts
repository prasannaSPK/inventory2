export interface User { id: number; email: string; fullName: string; role: 'CUSTOMER' | 'ADMIN' }
export interface TokenResponse { accessToken: string; tokenType: string; expiresIn: number; user: User }
export interface Product {
  id: number; sku: string; name: string; description?: string; price: number;
  stock: number; active: boolean; version: number; updatedAt: string;
}
export interface Page<T> { content: T[]; totalElements: number; totalPages: number; number: number; size: number }
export interface CartLine { productId: number; sku: string; name: string; unitPrice: number; quantity: number; available: number; lineTotal: number }
export interface Cart { items: CartLine[]; total: number }
export interface OrderItem { productId: number; productName: string; unitPrice: number; quantity: number; lineTotal: number }
export interface Order { id: number; userId: number; status: string; total: number; idempotencyKey: string; createdAt: string; items: OrderItem[] }
export interface OrderSummary { id: number; status: string; total: number; createdAt: string }
export interface Problem { status: number; code?: string; detail?: string; errors?: { field: string; message: string }[]; [k: string]: unknown }
