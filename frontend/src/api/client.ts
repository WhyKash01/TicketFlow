import axios from 'axios';
import {
  Movie,
  EventItem,
  Show,
  Seat,
  Booking,
  Theatre,
  Screen,
  ScreenFormat,
  PaymentProvider,
  PaymentResponseItem,
  RefundResponseItem,
  NotificationItem,
  PageResponse,
  ShowOccupancySummary,
  TicketVerificationResult,
  ApiResponse,
  SeatLockResponse,
  ContiguousSeatResponse,
  User,
  AuthResponse,
  RegisterRequest,
  LoginRequest,
} from '@/types/models';

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api';
const USE_MOCK_FALLBACK = import.meta.env.VITE_USE_MOCK_FALLBACK === 'true';

const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 7000,
});

// Automatic JWT Token Attachment
api.interceptors.request.use((config) => {
  const token = localStorage.getItem('ticketflow_access_token');
  if (token && config.headers) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Singleton in-flight refresh promise to prevent token rotation race condition
let activeRefreshPromise: Promise<string | null> | null = null;

async function requestNewAccessToken(): Promise<string | null> {
  const refreshToken = localStorage.getItem('ticketflow_refresh_token');
  if (!refreshToken) return null;

  try {
    const res = await axios.post<ApiResponse<AuthResponse>>(
      `${import.meta.env.VITE_API_BASE_URL || '/api'}/auth/refresh`,
      { refreshToken }
    );
    if (res.data?.success && res.data.data) {
      const { accessToken, refreshToken: newRefreshToken } = res.data.data;
      localStorage.setItem('ticketflow_access_token', accessToken);
      localStorage.setItem('ticketflow_refresh_token', newRefreshToken);
      return accessToken;
    }
  } catch {
    localStorage.removeItem('ticketflow_access_token');
    localStorage.removeItem('ticketflow_refresh_token');
    localStorage.removeItem('ticketflow_user');
    if (typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('ticketflow:auth-expired'));
    }
  }
  return null;
}

// Automatic Refresh Token Handling on 401 Unauthorized
api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    const requestUrl = originalRequest?.url || '';

    // Do not attempt refresh on auth endpoints or if already retried
    const isAuthEndpoint =
      requestUrl.includes('/auth/login') ||
      requestUrl.includes('/auth/register') ||
      requestUrl.includes('/auth/refresh') ||
      requestUrl.includes('/auth/logout');

    if (error.response?.status === 401 && !originalRequest?._retry && !isAuthEndpoint) {
      originalRequest._retry = true;

      if (!activeRefreshPromise) {
        activeRefreshPromise = requestNewAccessToken().finally(() => {
          activeRefreshPromise = null;
        });
      }

      const newAccessToken = await activeRefreshPromise;
      if (newAccessToken && originalRequest.headers) {
        originalRequest.headers.Authorization = `Bearer ${newAccessToken}`;
        return api(originalRequest);
      }
    }
    return Promise.reject(error);
  }
);

// Fallback mock dataset for local UI preview
const MOCK_MOVIES: Movie[] = [
  {
    id: 1,
    title: "Dune: Part Two",
    description: "Paul Atreides unites with Chani and the Fremen while seeking revenge against the conspirators who destroyed his family.",
    genre: "Sci-Fi / Adventure",
    language: "English, Hindi",
    durationMinutes: 166,
    rating: 8.8,
    certificate: "U/A",
    posterUrl: "https://images.unsplash.com/photo-1534447677768-be436bb09401?w=600&auto=format&fit=crop&q=80",
    backdropUrl: "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=1200&auto=format&fit=crop&q=80",
    trailerUrl: "https://www.youtube.com/watch?v=Way9Dexny3w",
    isTrending: true
  },
  {
    id: 2,
    title: "Oppenheimer",
    description: "The story of American scientist J. Robert Oppenheimer and his role in the development of the atomic bomb.",
    genre: "Biography / Drama",
    language: "English, Hindi",
    durationMinutes: 180,
    rating: 8.9,
    certificate: "A",
    posterUrl: "https://images.unsplash.com/photo-1440404653325-ab127d49abc1?w=600&auto=format&fit=crop&q=80",
    backdropUrl: "https://images.unsplash.com/photo-1478760329108-5c3ed9d495a0?w=1200&auto=format&fit=crop&q=80",
    trailerUrl: "https://www.youtube.com/watch?v=uYPbbksJxIg",
    isTrending: true
  },
  {
    id: 3,
    title: "Interstellar",
    description: "When Earth becomes uninhabitable in the future, a farmer and ex-NASA pilot is tasked with piloting a spacecraft.",
    genre: "Sci-Fi / Drama",
    language: "English",
    durationMinutes: 169,
    rating: 8.7,
    certificate: "U/A",
    posterUrl: "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=600&auto=format&fit=crop&q=80",
    backdropUrl: "https://images.unsplash.com/photo-1446776811953-b23d57bd21aa?w=1200&auto=format&fit=crop&q=80",
    trailerUrl: "https://www.youtube.com/watch?v=zSWdZVtXT7E",
    isTrending: false
  }
];

const MOCK_EVENTS: EventItem[] = [
  {
    id: 1,
    title: "Coldplay: Music of the Spheres World Tour",
    description: "Experience an unforgettable night under the stars with Chris Martin and Coldplay live in concert.",
    category: "Music Concert",
    performer: "Coldplay",
    venue: "DY Patil Stadium",
    city: "Mumbai",
    bannerUrl: "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=1000&auto=format&fit=crop&q=80",
    priceStartingFrom: 2500,
    isFeatured: true
  },
  {
    id: 2,
    title: "Zakir Khan - Tathastu Live Standup",
    description: "India's favorite storyteller is back with his signature blend of relatable humor and poetic emotion.",
    category: "Comedy",
    performer: "Zakir Khan",
    venue: "Jawaharlal Nehru Stadium",
    city: "Delhi-NCR",
    bannerUrl: "https://images.unsplash.com/photo-1585699324551-f6c309eedeca?w=1000&auto=format&fit=crop&q=80",
    priceStartingFrom: 999,
    isFeatured: true
  }
];

const MOCK_SHOWS: Show[] = [
  {
    id: 101,
    movieId: 1,
    theatreId: 1,
    theatreName: "PVR P[XL] Phoenix Palladium",
    screenName: "Screen 1 (IMAX Laser)",
    movieTitle: "Dune: Part Two",
    city: "Mumbai",
    startTime: "14:30",
    endTime: "17:15",
    soundExperience: "IMAX 12-Track Immersive Audio",
    basePrice: 420.00
  },
  {
    id: 102,
    movieId: 1,
    theatreId: 1,
    theatreName: "PVR P[XL] Phoenix Palladium",
    screenName: "Screen 1 (IMAX Laser)",
    movieTitle: "Dune: Part Two",
    city: "Mumbai",
    startTime: "19:00",
    endTime: "21:45",
    soundExperience: "IMAX 12-Track Immersive Audio",
    basePrice: 490.00
  },
  {
    id: 103,
    movieId: 1,
    theatreId: 2,
    theatreName: "INOX Megaplex Inorbit Mall",
    screenName: "Screen 2 (Dolby Atmos)",
    movieTitle: "Dune: Part Two",
    city: "Mumbai",
    startTime: "18:15",
    endTime: "21:00",
    soundExperience: "Dolby Atmos 64-Channel",
    basePrice: 380.00
  }
];

function generateMockSeats(showId: number): Seat[] {
  const seats: Seat[] = [];
  const rows = ['A', 'B', 'C', 'D', 'E', 'F', 'G', 'H'];
  let idCounter = 1;

  rows.forEach((row) => {
    let tier: Seat['tier'] = 'SILVER';
    let price = 220;
    if (row === 'A' || row === 'B') {
      tier = 'PLATINUM';
      price = 450;
    } else if (row === 'C' || row === 'D' || row === 'E') {
      tier = 'GOLD';
      price = 320;
    }

    for (let col = 1; col <= 12; col++) {
      const isBooked = (row === 'C' && (col === 4 || col === 5)) || (row === 'F' && col === 8);
      const isLocked = (row === 'B' && (col === 6 || col === 7));

      seats.push({
        id: idCounter++,
        showId: showId,
        seatNumber: `${row}${col}`,
        rowName: row,
        colIndex: col,
        tier: tier,
        price: price,
        status: isBooked ? 'BOOKED' : (isLocked ? 'LOCKED' : 'AVAILABLE'),
        lockedByUserId: isLocked ? 'user_other_99' : null
      });
    }
  });

  return seats;
}

export const catalogApi = {
  getMovies: async (): Promise<Movie[]> => {
    try {
      const res = await api.get<ApiResponse<Movie[]>>('/catalog/movies');
      return res.data.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) return MOCK_MOVIES;
      throw err;
    }
  },
  filterMovies: async (params: {
    query?: string;
    genre?: string;
    language?: string;
    trending?: boolean;
    page?: number;
    size?: number;
    sortBy?: string;
    sortDir?: 'asc' | 'desc';
  }): Promise<PageResponse<Movie>> => {
    const res = await api.get<ApiResponse<PageResponse<Movie>>>('/catalog/movies/filter', { params });
    return res.data.data;
  },
  getMovieById: async (id: number | string): Promise<Movie> => {
    try {
      const res = await api.get<ApiResponse<Movie>>(`/catalog/movies/${id}`);
      return res.data.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) return MOCK_MOVIES.find(m => m.id === Number(id)) || MOCK_MOVIES[0];
      throw err;
    }
  },
  createMovie: async (movie: Partial<Movie>): Promise<Movie> => {
    const res = await api.post<ApiResponse<Movie>>('/catalog/movies', movie);
    return res.data.data;
  },
  updateMovie: async (id: number, movie: Partial<Movie>): Promise<Movie> => {
    const res = await api.put<ApiResponse<Movie>>(`/catalog/movies/${id}`, movie);
    return res.data.data;
  },
  deactivateMovie: async (id: number): Promise<boolean> => {
    const res = await api.delete<ApiResponse<boolean>>(`/catalog/movies/${id}`);
    return res.data.data;
  },
  getEvents: async (): Promise<EventItem[]> => {
    try {
      const res = await api.get<ApiResponse<EventItem[]>>('/catalog/events');
      return res.data.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) return MOCK_EVENTS;
      throw err;
    }
  },
  getTheatresByCity: async (city?: string): Promise<Theatre[]> => {
    const res = await api.get<ApiResponse<Theatre[]>>('/catalog/theatres', {
      params: city ? { city } : undefined,
    });
    return res.data.data;
  },
  createTheatre: async (theatre: Partial<Theatre>): Promise<Theatre> => {
    const res = await api.post<ApiResponse<Theatre>>('/catalog/theatres', theatre);
    return res.data.data;
  },
  addScreenToTheatre: async (theatreId: number, screen: Partial<Screen>): Promise<Screen> => {
    const res = await api.post<ApiResponse<Screen>>(`/catalog/theatres/${theatreId}/screens`, screen);
    return res.data.data;
  },
  getShowsForMovie: async (movieId: number, city?: string): Promise<Show[]> => {
    try {
      const res = await api.get<ApiResponse<Show[]>>(`/catalog/shows?movieId=${movieId}&city=${city || 'Mumbai'}`);
      return res.data.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) return MOCK_SHOWS.filter(s => s.movieId === Number(movieId));
      throw err;
    }
  },
  filterShows: async (params: {
    movieId?: number;
    theatreId?: number;
    city?: string;
    date?: string;
    format?: ScreenFormat;
    maxPrice?: number;
    page?: number;
    size?: number;
  }): Promise<PageResponse<Show>> => {
    const res = await api.get<ApiResponse<PageResponse<Show>>>('/catalog/shows/filter', { params });
    return res.data.data;
  },
  createShow: async (show: Partial<Show>): Promise<Show> => {
    const res = await api.post<ApiResponse<Show>>('/catalog/shows', show);
    return res.data.data;
  },
  cancelShow: async (showId: number): Promise<boolean> => {
    const res = await api.delete<ApiResponse<boolean>>(`/catalog/shows/${showId}`);
    return res.data.data;
  },
};

export const bookingApi = {
  getSeats: async (showId: number, userId?: string): Promise<Seat[]> => {
    try {
      const res = await api.get<ApiResponse<Seat[]>>(`/bookings/shows/${showId}/seats?userId=${userId || 'user_guest'}`);
      return res.data.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) return generateMockSeats(showId);
      throw err;
    }
  },
  getShowLiveStreamUrl: (showId: number): string => `${API_BASE_URL}/bookings/shows/${showId}/live`,
  getShowOccupancySummary: async (showId: number): Promise<ShowOccupancySummary> => {
    const res = await api.get<ApiResponse<ShowOccupancySummary>>(`/bookings/shows/${showId}/summary`);
    return res.data.data;
  },
  lockSeats: async (showId: number, userId: string, seatIds: number[]): Promise<ApiResponse<SeatLockResponse>> => {
    try {
      const res = await api.post<ApiResponse<SeatLockResponse>>('/bookings/lock-seats', {
        showId,
        userId,
        seatIds,
        ttlSeconds: 600
      });
      return res.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) {
        return {
          success: true,
          data: {
            locked: true,
            lockId: 'lock_' + Math.random().toString(36).substring(7),
            showId,
            lockedSeatIds: seatIds,
            expiresAtEpochMs: Date.now() + 600000,
            message: "Seats locked successfully for 10 minutes in Redis!"
          }
        };
      }
      throw err;
    }
  },
  unlockSeats: async (showId: number, userId: string, seatIds: number[]): Promise<boolean> => {
    const res = await api.post<ApiResponse<boolean>>(`/bookings/unlock-seats?showId=${showId}&userId=${encodeURIComponent(userId)}`, seatIds);
    return res.data.data;
  },
  autoAllocateContiguous: async (showId: number, seatCount: number, preferredTier?: string): Promise<ApiResponse<ContiguousSeatResponse>> => {
    try {
      const res = await api.post<ApiResponse<ContiguousSeatResponse>>('/bookings/auto-allocate', {
        showId,
        seatCount,
        preferredTier
      });
      return res.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) {
        const seats = generateMockSeats(showId).filter(s => s.status === 'AVAILABLE');
        const allocated = seats.slice(0, seatCount);
        return {
          success: true,
          data: {
            found: true,
            showId,
            rowName: allocated[0]?.rowName || 'D',
            allocatedSeats: allocated,
            algorithmUsed: 'SegmentTree-ContiguousAllocation',
            message: `SegmentTree found ${seatCount} contiguous seats in Row ${allocated[0]?.rowName || 'D'}!`
          }
        };
      }
      throw err;
    }
  },
  initiateBooking: async (bookingData: {
    userId: string;
    userEmail?: string;
    userPhone?: string;
    showId: number;
    movieTitle: string;
    theatreName: string;
    screenName: string;
    showTime: string;
    seatIds: number[];
    totalAmount: string | number;
    paymentMethod: string;
  }): Promise<ApiResponse<Booking>> => {
    try {
      const res = await api.post<ApiResponse<Booking>>('/bookings/initiate', bookingData);
      return res.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) {
        const ref = "TF-" + Math.floor(1000 + Math.random() * 9000) + "-X9K";
        return {
          success: true,
          data: {
            bookingId: 'book_' + Date.now(),
            bookingReference: ref,
            userId: bookingData.userId,
            showId: bookingData.showId,
            movieTitle: bookingData.movieTitle,
            theatreName: bookingData.theatreName,
            screenName: bookingData.screenName,
            showTime: bookingData.showTime,
            seatNumbers: bookingData.seatIds.map(id => 'Seat-' + id),
            totalAmount: bookingData.totalAmount,
            status: 'PAYMENT_PENDING',
            createdAt: new Date().toISOString()
          }
        };
      }
      throw err;
    }
  },
  confirmBooking: async (bookingId: string, transactionId: string): Promise<ApiResponse<{ bookingId: string; status: string }>> => {
    try {
      const res = await api.post<ApiResponse<{ bookingId: string; status: string }>>(`/bookings/${bookingId}/confirm?transactionId=${transactionId}`);
      return res.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) {
        return {
          success: true,
          data: {
            bookingId,
            status: 'CONFIRMED'
          }
        };
      }
      throw err;
    }
  },
  cancelBooking: async (bookingId: string, reason = 'Cancelled by customer'): Promise<Booking> => {
    const res = await api.post<ApiResponse<Booking>>(`/bookings/${bookingId}/cancel`, null, {
      params: { reason },
    });
    return res.data.data;
  },
  getBookingById: async (bookingId: string): Promise<Booking> => {
    const res = await api.get<ApiResponse<Booking>>(`/bookings/${bookingId}`);
    return res.data.data;
  },
  getBookingByReference: async (bookingRef: string): Promise<Booking> => {
    const res = await api.get<ApiResponse<Booking>>(`/bookings/reference/${encodeURIComponent(bookingRef)}`);
    return res.data.data;
  },
  getUserBookings: async (userId: string): Promise<Booking[]> => {
    const res = await api.get<ApiResponse<Booking[]>>(`/bookings/user/${encodeURIComponent(userId)}`);
    return res.data.data;
  },
  verifyTicket: async (params: { qrPayload?: string; bookingReference?: string }): Promise<TicketVerificationResult> => {
    const res = await api.post<ApiResponse<TicketVerificationResult>>('/bookings/verify-ticket', null, { params });
    return res.data.data;
  },
};

export const paymentApi = {
  processPayment: async (paymentData: {
    bookingId: string;
    userId: string;
    amount: string | number;
    paymentMethod: string;
    idempotencyKey: string;
    provider?: PaymentProvider;
    simulateFailure?: boolean;
  }): Promise<ApiResponse<PaymentResponseItem>> => {
    try {
      const res = await api.post<ApiResponse<PaymentResponseItem>>('/payments/process', paymentData);
      return res.data;
    } catch (err) {
      if (USE_MOCK_FALLBACK) {
        if (paymentData.simulateFailure) {
          throw new Error("Simulated bank payment decline (Saga compensation triggered)");
        }
        return {
          success: true,
          data: {
            transactionId: "TX-" + Math.random().toString(36).substring(2, 10).toUpperCase(),
            bookingId: paymentData.bookingId,
            amount: paymentData.amount,
            status: 'SUCCESS',
            provider: paymentData.provider || 'MOCK',
          }
        };
      }
      throw err;
    }
  },
  getUserPayments: async (userId: string): Promise<PaymentResponseItem[]> => {
    const res = await api.get<ApiResponse<PaymentResponseItem[]>>(`/payments/user/${encodeURIComponent(userId)}`);
    return res.data.data;
  },
  getPaymentByBooking: async (bookingId: string): Promise<PaymentResponseItem> => {
    const res = await api.get<ApiResponse<PaymentResponseItem>>(`/payments/booking/${encodeURIComponent(bookingId)}`);
    return res.data.data;
  },
  processRefund: async (refundData: {
    bookingId?: string;
    transactionId?: string;
    amount?: number;
    reason?: string;
    idempotencyKey?: string;
  }): Promise<RefundResponseItem> => {
    const res = await api.post<ApiResponse<RefundResponseItem>>('/payments/refund', refundData);
    return res.data.data;
  },
  getRefundsByBooking: async (bookingId: string): Promise<RefundResponseItem[]> => {
    const res = await api.get<ApiResponse<RefundResponseItem[]>>(`/payments/booking/${encodeURIComponent(bookingId)}/refunds`);
    return res.data.data;
  },
};

export const notificationApi = {
  getMyNotifications: async (): Promise<NotificationItem[]> => {
    const res = await api.get<ApiResponse<NotificationItem[]>>('/notifications/my-notifications');
    return res.data.data;
  },
  getUnreadCount: async (): Promise<number> => {
    const res = await api.get<ApiResponse<{ unreadCount: number }>>('/notifications/my-notifications/unread-count');
    return res.data.data.unreadCount;
  },
  markAsRead: async (id: number): Promise<NotificationItem> => {
    const res = await api.patch<ApiResponse<NotificationItem>>(`/notifications/${id}/read`);
    return res.data.data;
  },
  markAllAsRead: async (): Promise<number> => {
    const res = await api.patch<ApiResponse<{ markedRead: number }>>('/notifications/my-notifications/read-all');
    return res.data.data.markedRead;
  },
  getBookingNotifications: async (bookingReference: string): Promise<NotificationItem[]> => {
    const res = await api.get<ApiResponse<NotificationItem[]>>(`/notifications/booking/${encodeURIComponent(bookingReference)}`);
    return res.data.data;
  },
};

export const authApi = {
  register: async (data: RegisterRequest): Promise<ApiResponse<AuthResponse>> => {
    const res = await api.post<ApiResponse<AuthResponse>>('/auth/register', data);
    if (res.data?.success && res.data.data) {
      localStorage.setItem('ticketflow_access_token', res.data.data.accessToken);
      localStorage.setItem('ticketflow_refresh_token', res.data.data.refreshToken);
    }
    return res.data;
  },
  login: async (data: LoginRequest): Promise<ApiResponse<AuthResponse>> => {
    const res = await api.post<ApiResponse<AuthResponse>>('/auth/login', data);
    if (res.data?.success && res.data.data) {
      localStorage.setItem('ticketflow_access_token', res.data.data.accessToken);
      localStorage.setItem('ticketflow_refresh_token', res.data.data.refreshToken);
    }
    return res.data;
  },
  logout: async (): Promise<void> => {
    const refreshToken = localStorage.getItem('ticketflow_refresh_token');
    try {
      if (refreshToken) {
        await api.post('/auth/logout', { refreshToken });
      }
    } catch {
      // Continue cleanup even if server unreachable
    } finally {
      localStorage.removeItem('ticketflow_access_token');
      localStorage.removeItem('ticketflow_refresh_token');
      localStorage.removeItem('ticketflow_user');
    }
  },
  getCurrentUser: async (): Promise<{ user: User | null; isUnauthorized: boolean }> => {
    try {
      const res = await api.get<ApiResponse<User>>('/auth/me');
      return { user: res.data?.data || null, isUnauthorized: false };
    } catch (err: any) {
      const is401 = err.response?.status === 401;
      return { user: null, isUnauthorized: is401 };
    }
  }
};

