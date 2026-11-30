import React, { useEffect, useState } from 'react';
import { Ticket, QrCode, ArrowLeft, Download, RefreshCw, XCircle } from 'lucide-react';
import { bookingApi } from '@/api/client';
import { useAppDispatch, useAppSelector } from '@/store/hooks';
import { setUserBookings, updateBookingInList } from '@/store/slices/bookingSlice';
import { BookingStatus } from '@/types/models';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Card } from '@/components/ui/card';

interface MyBookingsPageProps {
  onBackToHome: () => void;
}

export default function MyBookingsPage({ onBackToHome }: MyBookingsPageProps) {
  const dispatch = useAppDispatch();
  const { userBookings } = useAppSelector((state) => state.booking);
  const { isAuthenticated, user } = useAppSelector((state) => state.auth);
  const [loading, setLoading] = useState(false);
  const [cancellingId, setCancellingId] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const fetchBookings = async () => {
    if (!isAuthenticated || !user) return;
    setLoading(true);
    setErrorMsg(null);
    try {
      const liveBookings = await bookingApi.getUserBookings(String(user.id));
      dispatch(setUserBookings(liveBookings || []));
    } catch {
      // Keep persisted local bookings if backend is offline
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchBookings();
  }, [isAuthenticated, user?.id]);

  const handleCancelBooking = async (bookingId: string) => {
    setCancellingId(bookingId);
    setErrorMsg(null);
    try {
      const updated = await bookingApi.cancelBooking(bookingId, 'Cancelled by customer from My Bookings');
      dispatch(updateBookingInList(updated));
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Unable to cancel booking right now.';
      setErrorMsg(msg);
    } finally {
      setCancellingId(null);
    }
  };

  const getStatusVariant = (status: BookingStatus): 'emerald' | 'amber' | 'destructive' | 'outline' => {
    if (status === 'CONFIRMED') return 'emerald';
    if (status === 'PAYMENT_PENDING' || status === 'SEATS_LOCKED' || status === 'PENDING') return 'amber';
    if (status === 'CANCELLED' || status === 'EXPIRED') return 'destructive';
    return 'outline';
  };

  return (
    <div className="space-y-6 max-w-4xl mx-auto pb-16 animate-fade-in">
      {/* Top Header */}
      <div className="flex items-center justify-between pb-4 border-b border-slate-800">
        <div className="flex items-center gap-3">
          <Button variant="outline" size="icon" onClick={onBackToHome} className="rounded-full">
            <ArrowLeft className="w-4 h-4" />
          </Button>
          <div>
            <h1 className="text-xl font-bold text-white">My Tickets & Bookings</h1>
            <p className="text-xs text-slate-400">View digital passes, status updates & trigger cancellations</p>
          </div>
        </div>

        {isAuthenticated && (
          <Button
            variant="outline"
            size="sm"
            onClick={fetchBookings}
            disabled={loading}
            className="text-xs flex items-center gap-1.5"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
            <span>Sync</span>
          </Button>
        )}
      </div>

      {errorMsg && (
        <div className="p-3 rounded-xl bg-rose-950/60 border border-rose-500/40 text-xs text-rose-300">
          {errorMsg}
        </div>
      )}

      {userBookings.length === 0 ? (
        <Card className="p-12 text-center bg-slate-900/40 border-slate-800 rounded-3xl space-y-3">
          <div className="w-12 h-12 rounded-full bg-slate-800 text-slate-500 flex items-center justify-center mx-auto">
            <Ticket className="w-6 h-6" />
          </div>
          <h3 className="text-base font-bold text-slate-300">No Tickets Yet</h3>
          <p className="text-xs text-slate-500 max-w-sm mx-auto">
            You haven't booked any movie or event tickets. Explore trending movies to get started!
          </p>
          <Button variant="default" size="sm" onClick={onBackToHome} className="mt-3 text-xs">
            Browse Movies
          </Button>
        </Card>
      ) : (
        <div className="space-y-4">
          {userBookings.map((b) => (
            <Card
              key={b.bookingId}
              className="bg-slate-900/70 border-slate-800 hover:border-slate-700 p-5 flex flex-col md:flex-row items-start md:items-center justify-between gap-4 transition-all"
            >
              <div className="space-y-1.5">
                <div className="flex items-center gap-2">
                  <Badge variant="rose" className="font-mono text-xs font-bold">
                    {b.bookingReference}
                  </Badge>
                  <Badge variant={getStatusVariant(b.status)} className="text-[10px] uppercase font-bold">
                    {b.status}
                  </Badge>
                </div>
                <h3 className="text-base font-bold text-white">{b.movieTitle || 'Movie Ticket'}</h3>
                <p className="text-xs text-slate-400">
                  {b.theatreName} • {b.screenName} • {b.showTime}
                </p>
                <div className="flex flex-wrap items-center gap-3 text-xs text-slate-300 pt-1">
                  <span>
                    Seats:{' '}
                    <strong className="text-white">
                      {Array.isArray(b.seatNumbers) && b.seatNumbers.length > 0 ? b.seatNumbers.join(', ') : 'N/A'}
                    </strong>
                  </span>
                  <span>•</span>
                  <span>
                    Total: <strong className="text-emerald-400">₹{b.totalAmount}</strong>
                  </span>
                  {b.basePrice !== undefined && (
                    <span className="text-[11px] text-slate-400">
                      (Base ₹{b.basePrice} + Fee ₹{b.convenienceFee ?? 0} + GST ₹{b.taxes ?? 0})
                    </span>
                  )}
                </div>
              </div>

              <div className="flex items-center gap-2.5 w-full md:w-auto pt-3 md:pt-0 border-t md:border-t-0 border-slate-800">
                {b.status === 'CONFIRMED' && (
                  <>
                    <div
                      className="w-12 h-12 bg-white p-1 rounded-lg flex items-center justify-center"
                      title={b.qrCodePayload || b.bookingReference}
                    >
                      <QrCode className="w-10 h-10 text-slate-950" />
                    </div>
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => window.print()}
                      className="flex items-center gap-1.5"
                    >
                      <Download className="w-3.5 h-3.5" />
                      <span>Print</span>
                    </Button>
                  </>
                )}

                {(b.status === 'CONFIRMED' || b.status === 'PAYMENT_PENDING') && (
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={cancellingId === b.bookingId}
                    onClick={() => handleCancelBooking(b.bookingId)}
                    className="flex items-center gap-1.5 border-rose-500/40 text-rose-400 hover:bg-rose-500/10"
                  >
                    <XCircle className="w-3.5 h-3.5" />
                    <span>{cancellingId === b.bookingId ? 'Cancelling...' : 'Cancel'}</span>
                  </Button>
                )}
              </div>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
}
