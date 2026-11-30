import React, { useState } from 'react';
import {
  ShieldCheck,
  Film,
  QrCode,
  RotateCcw,
  PlusCircle,
  CheckCircle2,
  XCircle,
  BarChart3,
  ArrowLeft,
} from 'lucide-react';
import { bookingApi, catalogApi, paymentApi } from '@/api/client';
import { useAppSelector } from '@/store/hooks';
import {
  Movie,
  RefundResponseItem,
  ScreenFormat,
  ShowOccupancySummary,
  TicketVerificationResult,
} from '@/types/models';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Card } from '@/components/ui/card';

interface AdminDashboardProps {
  onBackToHome: () => void;
}

type AdminTab = 'catalog' | 'scanner' | 'refunds';

export default function AdminDashboard({ onBackToHome }: AdminDashboardProps) {
  const { user } = useAppSelector((state) => state.auth);
  const { selectedCity } = useAppSelector((state) => state.city);
  const [activeTab, setActiveTab] = useState<AdminTab>('catalog');
  const [statusMessage, setStatusMessage] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // Catalog form states
  const [movieTitle, setMovieTitle] = useState('');
  const [movieGenre, setMovieGenre] = useState('Sci-Fi / Action');
  const [movieLanguage, setMovieLanguage] = useState('English, Hindi');
  const [movieDuration, setMovieDuration] = useState(150);
  const [createdMovie, setCreatedMovie] = useState<Movie | null>(null);

  const [showMovieId, setShowMovieId] = useState('1');
  const [showTheatreId, setShowTheatreId] = useState('1');
  const [showScreenId, setShowScreenId] = useState('1');
  const [showDate, setShowDate] = useState(new Date().toISOString().split('T')[0]);
  const [showTime, setShowTime] = useState('19:30');
  const [showFormat, setShowFormat] = useState<ScreenFormat>('IMAX_3D');
  const [showBasePrice, setShowBasePrice] = useState('450.00');

  // Scanner & Occupancy states
  const [scanInput, setScanInput] = useState('');
  const [scanResult, setScanResult] = useState<TicketVerificationResult | null>(null);
  const [occupancyShowId, setOccupancyShowId] = useState('1');
  const [occupancy, setOccupancy] = useState<ShowOccupancySummary | null>(null);

  // Refund states
  const [refundBookingId, setRefundBookingId] = useState('');
  const [refundAmount, setRefundAmount] = useState('');
  const [refundReason, setRefundReason] = useState('Admin manual refund');
  const [refundResult, setRefundResult] = useState<RefundResponseItem | null>(null);

  if (!user || user.role !== 'ROLE_ADMIN') {
    return (
      <Card className="max-w-lg mx-auto my-12 p-8 text-center bg-slate-900/70 border-slate-800 space-y-3">
        <ShieldCheck className="w-10 h-10 text-rose-500 mx-auto" />
        <h2 className="text-lg font-bold text-white">Admin Access Required</h2>
        <p className="text-xs text-slate-400">
          This area is restricted to accounts with <code className="text-rose-400">ROLE_ADMIN</code>.
        </p>
        <Button variant="outline" size="sm" onClick={onBackToHome}>
          Return Home
        </Button>
      </Card>
    );
  }

  const handleCreateMovie = async (e: React.FormEvent) => {
    e.preventDefault();
    setStatusMessage(null);
    try {
      const saved = await catalogApi.createMovie({
        title: movieTitle,
        genre: movieGenre,
        language: movieLanguage,
        durationMinutes: Number(movieDuration),
        rating: 8.5,
        certificate: 'U/A',
        description: `${movieTitle} — Added via TicketFlow Admin Console.`,
        posterUrl: 'https://images.unsplash.com/photo-1534447677768-be436bb09401?w=600&auto=format&fit=crop&q=80',
        isTrending: true,
      });
      setCreatedMovie(saved);
      setShowMovieId(String(saved.id));
      setMovieTitle('');
      setStatusMessage({ type: 'success', text: `Movie "${saved.title}" created (ID: ${saved.id}).` });
    } catch (err: unknown) {
      setStatusMessage({ type: 'error', text: err instanceof Error ? err.message : 'Failed to create movie.' });
    }
  };

  const handleCreateShow = async (e: React.FormEvent) => {
    e.preventDefault();
    setStatusMessage(null);
    try {
      const saved = await catalogApi.createShow({
        movieId: Number(showMovieId),
        theatreId: Number(showTheatreId),
        screenId: Number(showScreenId),
        city: selectedCity,
        showDate,
        startTime: showTime,
        screenFormat: showFormat,
        basePrice: Number(showBasePrice),
      });
      setStatusMessage({
        type: 'success',
        text: `Show scheduled (ID: ${saved.id}) for "${saved.movieTitle}" at ${saved.startTime} (${saved.priceTiers?.length || 0} price tiers generated).`,
      });
    } catch (err: unknown) {
      setStatusMessage({ type: 'error', text: err instanceof Error ? err.message : 'Failed to schedule show.' });
    }
  };

  const handleVerifyTicket = async (e: React.FormEvent) => {
    e.preventDefault();
    setScanResult(null);
    setStatusMessage(null);
    const trimmed = scanInput.trim();
    if (!trimmed) return;
    try {
      const res = await bookingApi.verifyTicket(
        trimmed.startsWith('TICKETFLOW|') ? { qrPayload: trimmed } : { bookingReference: trimmed }
      );
      setScanResult(res);
    } catch (err: unknown) {
      setStatusMessage({ type: 'error', text: err instanceof Error ? err.message : 'Verification failed.' });
    }
  };

  const handleFetchOccupancy = async () => {
    setStatusMessage(null);
    try {
      const data = await bookingApi.getShowOccupancySummary(Number(occupancyShowId));
      setOccupancy(data);
    } catch (err: unknown) {
      setStatusMessage({ type: 'error', text: err instanceof Error ? err.message : 'Failed to load occupancy.' });
    }
  };

  const handleProcessRefund = async (e: React.FormEvent) => {
    e.preventDefault();
    setRefundResult(null);
    setStatusMessage(null);
    try {
      const res = await paymentApi.processRefund({
        bookingId: refundBookingId.trim(),
        amount: refundAmount ? Number(refundAmount) : undefined,
        reason: refundReason,
        idempotencyKey: `admin_ref_${refundBookingId.trim()}_${Date.now()}`,
      });
      setRefundResult(res);
      setStatusMessage({ type: 'success', text: `Refund ${res.refundReference} processed successfully.` });
    } catch (err: unknown) {
      setStatusMessage({ type: 'error', text: err instanceof Error ? err.message : 'Refund failed.' });
    }
  };

  return (
    <div className="space-y-6 max-w-5xl mx-auto pb-16 animate-fade-in">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pb-4 border-b border-slate-800">
        <div className="flex items-center gap-3">
          <Button variant="outline" size="icon" onClick={onBackToHome} className="rounded-full">
            <ArrowLeft className="w-4 h-4" />
          </Button>
          <div>
            <div className="flex items-center gap-2">
              <h1 className="text-xl font-bold text-white">Admin Operations Console</h1>
              <Badge variant="rose" className="text-[10px]">ROLE_ADMIN</Badge>
            </div>
            <p className="text-xs text-slate-400">Manage catalog, scan gate QR tickets & issue refunds</p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <Button
            variant={activeTab === 'catalog' ? 'default' : 'outline'}
            size="sm"
            onClick={() => setActiveTab('catalog')}
            className="text-xs gap-1.5"
          >
            <Film className="w-3.5 h-3.5" />
            Catalog
          </Button>
          <Button
            variant={activeTab === 'scanner' ? 'default' : 'outline'}
            size="sm"
            onClick={() => setActiveTab('scanner')}
            className="text-xs gap-1.5"
          >
            <QrCode className="w-3.5 h-3.5" />
            Gate Scanner & Stats
          </Button>
          <Button
            variant={activeTab === 'refunds' ? 'default' : 'outline'}
            size="sm"
            onClick={() => setActiveTab('refunds')}
            className="text-xs gap-1.5"
          >
            <RotateCcw className="w-3.5 h-3.5" />
            Refunds
          </Button>
        </div>
      </div>

      {statusMessage && (
        <div
          className={`p-3 rounded-xl border text-xs ${
            statusMessage.type === 'success'
              ? 'bg-emerald-950/50 border-emerald-500/40 text-emerald-300'
              : 'bg-rose-950/50 border-rose-500/40 text-rose-300'
          }`}
        >
          {statusMessage.text}
        </div>
      )}

      {/* Tab 1: Catalog Management */}
      {activeTab === 'catalog' && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <Card className="p-6 bg-slate-900/70 border-slate-800 space-y-4">
            <h2 className="text-sm font-bold text-white flex items-center gap-2">
              <PlusCircle className="w-4 h-4 text-rose-500" />
              Add New Movie
            </h2>
            <form onSubmit={handleCreateMovie} className="space-y-3 text-xs">
              <input
                required
                value={movieTitle}
                onChange={(e) => setMovieTitle(e.target.value)}
                placeholder="Movie Title"
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
              />
              <input
                value={movieGenre}
                onChange={(e) => setMovieGenre(e.target.value)}
                placeholder="Genre"
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
              />
              <div className="grid grid-cols-2 gap-2">
                <input
                  value={movieLanguage}
                  onChange={(e) => setMovieLanguage(e.target.value)}
                  placeholder="Language"
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                />
                <input
                  type="number"
                  value={movieDuration}
                  onChange={(e) => setMovieDuration(Number(e.target.value))}
                  placeholder="Duration (mins)"
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                />
              </div>
              <Button type="submit" variant="gradient" size="sm" className="w-full">
                Create Movie
              </Button>
            </form>
            {createdMovie && (
              <p className="text-[11px] text-emerald-400">
                Last created: #{createdMovie.id} — {createdMovie.title} (slug: {createdMovie.slug})
              </p>
            )}
          </Card>

          <Card className="p-6 bg-slate-900/70 border-slate-800 space-y-4">
            <h2 className="text-sm font-bold text-white flex items-center gap-2">
              <PlusCircle className="w-4 h-4 text-amber-400" />
              Schedule Show ({selectedCity})
            </h2>
            <form onSubmit={handleCreateShow} className="space-y-3 text-xs">
              <div className="grid grid-cols-3 gap-2">
                <input
                  value={showMovieId}
                  onChange={(e) => setShowMovieId(e.target.value)}
                  placeholder="Movie ID"
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                />
                <input
                  value={showTheatreId}
                  onChange={(e) => setShowTheatreId(e.target.value)}
                  placeholder="Theatre ID"
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                />
                <input
                  value={showScreenId}
                  onChange={(e) => setShowScreenId(e.target.value)}
                  placeholder="Screen ID"
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                />
              </div>
              <div className="grid grid-cols-2 gap-2">
                <input
                  type="date"
                  value={showDate}
                  onChange={(e) => setShowDate(e.target.value)}
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                />
                <input
                  type="time"
                  value={showTime}
                  onChange={(e) => setShowTime(e.target.value)}
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                />
              </div>
              <div className="grid grid-cols-2 gap-2">
                <select
                  value={showFormat}
                  onChange={(e) => setShowFormat(e.target.value as ScreenFormat)}
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                >
                  <option value="IMAX_3D">IMAX_3D</option>
                  <option value="DOLBY_ATMOS">DOLBY_ATMOS</option>
                  <option value="FOUR_DX">FOUR_DX</option>
                  <option value="REGULAR_2D">REGULAR_2D</option>
                </select>
                <input
                  value={showBasePrice}
                  onChange={(e) => setShowBasePrice(e.target.value)}
                  placeholder="Base Price (₹)"
                  className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
                />
              </div>
              <Button type="submit" variant="gradient" size="sm" className="w-full">
                Schedule Show (Auto-Generate Price Tiers)
              </Button>
            </form>
          </Card>
        </div>
      )}

      {/* Tab 2: Gate QR Scanner & Show Occupancy */}
      {activeTab === 'scanner' && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <Card className="p-6 bg-slate-900/70 border-slate-800 space-y-4">
            <h2 className="text-sm font-bold text-white flex items-center gap-2">
              <QrCode className="w-4 h-4 text-rose-500" />
              Gate QR Ticket Verification
            </h2>
            <form onSubmit={handleVerifyTicket} className="space-y-3 text-xs">
              <input
                value={scanInput}
                onChange={(e) => setScanInput(e.target.value)}
                placeholder="Paste QR payload (TICKETFLOW|REF:...) or Booking Ref"
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
              />
              <Button type="submit" variant="gradient" size="sm" className="w-full">
                Verify Ticket
              </Button>
            </form>

            {scanResult && (
              <div
                className={`p-4 rounded-xl border text-xs space-y-1.5 ${
                  scanResult.valid
                    ? 'bg-emerald-950/40 border-emerald-500/40 text-emerald-200'
                    : 'bg-rose-950/40 border-rose-500/40 text-rose-200'
                }`}
              >
                <div className="flex items-center gap-2 font-bold">
                  {scanResult.valid ? (
                    <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                  ) : (
                    <XCircle className="w-4 h-4 text-rose-400" />
                  )}
                  <span>{scanResult.message}</span>
                </div>
                {scanResult.valid && (
                  <p className="text-[11px] text-slate-300">
                    {scanResult.movieTitle} • {scanResult.theatreName} ({scanResult.screenName}) • Seats:{' '}
                    <strong>{scanResult.seatNumbers?.join(', ')}</strong>
                  </p>
                )}
              </div>
            )}
          </Card>

          <Card className="p-6 bg-slate-900/70 border-slate-800 space-y-4">
            <h2 className="text-sm font-bold text-white flex items-center gap-2">
              <BarChart3 className="w-4 h-4 text-indigo-400" />
              Live Show Occupancy
            </h2>
            <div className="flex gap-2 text-xs">
              <input
                value={occupancyShowId}
                onChange={(e) => setOccupancyShowId(e.target.value)}
                placeholder="Show ID"
                className="flex-1 px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
              />
              <Button variant="outline" size="sm" onClick={handleFetchOccupancy}>
                Fetch Stats
              </Button>
            </div>
            {occupancy && (
              <div className="grid grid-cols-2 gap-3 text-xs pt-2">
                <div className="p-3 rounded-xl bg-slate-950 border border-slate-800">
                  <span className="text-slate-400 block">Booked / Total</span>
                  <strong className="text-base text-white">
                    {occupancy.bookedSeats} / {occupancy.totalSeats}
                  </strong>
                </div>
                <div className="p-3 rounded-xl bg-slate-950 border border-slate-800">
                  <span className="text-slate-400 block">Occupancy</span>
                  <strong className="text-base text-emerald-400">{occupancy.occupancyPercent}%</strong>
                </div>
                <div className="p-3 rounded-xl bg-slate-950 border border-slate-800">
                  <span className="text-slate-400 block">Available</span>
                  <strong className="text-sm text-slate-200">{occupancy.availableSeats}</strong>
                </div>
                <div className="p-3 rounded-xl bg-slate-950 border border-slate-800">
                  <span className="text-slate-400 block">Redis Locked</span>
                  <strong className="text-sm text-amber-400">{occupancy.lockedSeats}</strong>
                </div>
              </div>
            )}
          </Card>
        </div>
      )}

      {/* Tab 3: Manual Refunds */}
      {activeTab === 'refunds' && (
        <Card className="max-w-lg p-6 bg-slate-900/70 border-slate-800 space-y-4">
          <h2 className="text-sm font-bold text-white flex items-center gap-2">
            <RotateCcw className="w-4 h-4 text-amber-400" />
            Issue Manual / Partial Refund
          </h2>
          <form onSubmit={handleProcessRefund} className="space-y-3 text-xs">
            <input
              required
              value={refundBookingId}
              onChange={(e) => setRefundBookingId(e.target.value)}
              placeholder="Booking ID (UUID)"
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
            />
            <input
              type="number"
              step="0.01"
              value={refundAmount}
              onChange={(e) => setRefundAmount(e.target.value)}
              placeholder="Amount (leave blank for full remaining refund)"
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
            />
            <input
              value={refundReason}
              onChange={(e) => setRefundReason(e.target.value)}
              placeholder="Refund Reason"
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-white"
            />
            <Button type="submit" variant="gradient" size="sm" className="w-full">
              Process Refund
            </Button>
          </form>

          {refundResult && (
            <div className="p-3 rounded-xl bg-slate-950 border border-slate-800 text-xs space-y-1 text-slate-300">
              <div>Status: <strong className="text-emerald-400">{refundResult.status}</strong></div>
              <div>Reference: <code className="text-amber-300">{refundResult.refundReference}</code></div>
              <div>Amount: <strong>₹{refundResult.refundAmount}</strong></div>
            </div>
          )}
        </Card>
      )}
    </div>
  );
}
