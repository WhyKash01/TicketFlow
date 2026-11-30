export type SeatTier = 'PLATINUM' | 'GOLD' | 'SILVER' | 'VIP';
export type SeatStatus = 'AVAILABLE' | 'LOCKED' | 'BOOKED' | 'BLOCKED';
export type BookingStatus = 'PENDING' | 'SEATS_LOCKED' | 'PAYMENT_PENDING' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED' | 'REFUNDED';
export type PaymentStatus = 'INITIATED' | 'PENDING' | 'SUCCESS' | 'FAILED' | 'REFUNDED';
export type PaymentProvider = 'MOCK' | 'RAZORPAY' | 'STRIPE';
export type ScreenFormat = 'REGULAR_2D' | 'IMAX_3D' | 'FOUR_DX' | 'DOLBY_ATMOS';
export type ShowStatus = 'OPEN' | 'HOUSEFULL' | 'CANCELLED' | 'COMPLETED';
export type NotificationChannel = 'EMAIL' | 'SMS' | 'WHATSAPP' | 'PUSH';

export interface Movie {
  id: number;
  title: string;
  slug?: string;
  description: string;
  genre: string;
  language: string;
  durationMinutes: number;
  rating: number;
  certificate?: string;
  posterUrl: string;
  backdropUrl?: string;
  trailerUrl?: string;
  releaseDate?: string;
  isTrending?: boolean;
  isActive?: boolean;
}

export interface EventItem {
  id: number;
  title: string;
  description: string;
  category: string;
  performer?: string;
  venue: string;
  city: string;
  bannerUrl: string;
  priceStartingFrom: number;
  isFeatured?: boolean;
}

export interface Screen {
  id: number;
  theatreId?: number;
  name: string;
  screenFormat: ScreenFormat | string;
  totalRows: number;
  seatsPerRow: number;
  totalCapacity: number;
  isActive?: boolean;
}

export interface Theatre {
  id: number;
  name: string;
  brand?: string;
  city: string;
  location?: string;
  address?: string;
  totalScreens?: number;
  isActive?: boolean;
  screens?: Screen[];
}

export interface ShowPriceTier {
  id?: number;
  tier: SeatTier;
  price: number;
}

export interface Show {
  id: number;
  movieId?: number;
  eventId?: number;
  theatreId: number;
  screenId?: number;
  movieTitle: string;
  theatreName: string;
  screenName: string;
  city: string;
  showDate?: string;
  startTime: string;
  endTime?: string;
  soundExperience?: string;
  screenFormat?: ScreenFormat | string;
  basePrice: number;
  status?: ShowStatus;
  priceTiers?: ShowPriceTier[];
}

export interface Seat {
  id: number;
  showId: number;
  seatNumber: string;
  rowName: string;
  rowOrder?: number;
  colIndex: number;
  tier: SeatTier;
  tierLabel?: string;
  seatWidth?: number;
  levelName?: string;
  hasWalkwayAfter?: boolean;
  isAccessible?: boolean;
  price: number;
  status: SeatStatus;
  lockedByUserId?: string | null;
  lockExpiresAtEpochMs?: number;
}

export interface BookingItem {
  id?: number;
  showSeatId: number;
  seatNumber: string;
  rowName: string;
  colIndex: number;
  tier: SeatTier;
  price: number;
}

export interface Booking {
  bookingId: string;
  bookingReference: string;
  userId: string;
  userEmail?: string;
  userPhone?: string;
  showId: number;
  movieTitle: string;
  theatreName: string;
  screenName: string;
  showTime: string;
  seatIds?: number[];
  seatNumbers: string[];
  items?: BookingItem[];
  basePrice?: number | string;
  convenienceFee?: number | string;
  taxes?: number | string;
  totalAmount: number | string;
  status: BookingStatus;
  paymentTransactionId?: string;
  qrCodePayload?: string;
  expiresAt?: string;
  createdAt: string;
  message?: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
}

export interface ShowOccupancySummary {
  showId: number;
  totalSeats: number;
  availableSeats: number;
  lockedSeats: number;
  bookedSeats: number;
  occupancyPercent: number;
}

export interface TicketVerificationResult {
  valid: boolean;
  bookingId?: string;
  bookingReference?: string;
  showId?: number;
  movieTitle?: string;
  theatreName?: string;
  screenName?: string;
  showTime?: string;
  seatNumbers?: string[];
  status?: string;
  message: string;
}

export interface PaymentResponseItem {
  transactionId: string;
  bookingId: string;
  amount: number | string;
  status: PaymentStatus;
  provider?: PaymentProvider;
  gatewayReference?: string;
  failureReason?: string;
  refundReference?: string;
  refundedAmount?: number | string;
  timestamp?: string;
}

export interface RefundResponseItem {
  refundId: string;
  transactionId: string;
  bookingId: string;
  refundAmount: number | string;
  refundReference?: string;
  status: string;
  reason?: string;
  timestamp?: string;
}

export interface NotificationItem {
  id: number;
  recipient: string;
  channel: NotificationChannel;
  subject: string;
  messageBody: string;
  templateCode?: string;
  bookingReference?: string;
  bookingId?: string;
  userId?: string;
  status: string;
  deliveryProvider?: string;
  isRead: boolean;
  sentAt: string;
  readAt?: string;
}

export interface ApiResponse<T> {
  success: boolean;
  message?: string;
  data: T;
  timestamp?: string;
}

export interface SeatLockResponse {
  locked: boolean;
  lockId?: string;
  showId: number;
  lockedSeatIds: number[];
  failedSeatIds?: number[];
  expiresAtEpochMs?: number;
  message?: string;
}

export interface ContiguousSeatResponse {
  found: boolean;
  showId: number;
  rowName?: string;
  allocatedSeats: Seat[];
  algorithmUsed?: string;
  message?: string;
}

export interface User {
  id: number;
  email: string;
  fullName: string;
  phoneNumber?: string;
  role: 'ROLE_CUSTOMER' | 'ROLE_ADMIN';
  createdAt?: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  userId: number;
  email: string;
  fullName: string;
  role: 'ROLE_CUSTOMER' | 'ROLE_ADMIN';
}

export interface RegisterRequest {
  fullName: string;
  email: string;
  password: string;
  phoneNumber?: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}
