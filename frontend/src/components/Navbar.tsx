import React, { useEffect, useState } from 'react';
import { Ticket, MapPin, Search, LogIn, LogOut, Bell, CheckCheck, ShieldCheck } from 'lucide-react';
import { useAppDispatch, useAppSelector } from '@/store/hooks';
import { setSelectedCity } from '@/store/slices/citySlice';
import { openAuthModal, logout } from '@/store/slices/authSlice';
import { authApi, notificationApi } from '@/api/client';
import { NotificationItem } from '@/types/models';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';

interface NavbarProps {
  onNavigate: (page: 'home' | 'movie-detail' | 'seat-booking' | 'my-bookings' | 'admin') => void;
  currentPage: string;
}

export default function Navbar({ onNavigate, currentPage }: NavbarProps) {
  const dispatch = useAppDispatch();
  const { selectedCity, availableCities } = useAppSelector((state) => state.city);
  const { userBookings } = useAppSelector((state) => state.booking);
  const { isAuthenticated, user } = useAppSelector((state) => state.auth);

  const [notifOpen, setNotifOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);

  useEffect(() => {
    if (!isAuthenticated || !user) {
      setUnreadCount(0);
      setNotifications([]);
      return;
    }
    notificationApi.getUnreadCount()
      .then((count) => setUnreadCount(count || 0))
      .catch(() => {
        // Notification service optional when offline
      });
  }, [isAuthenticated, user?.id]);

  const handleToggleNotifications = async () => {
    const nextOpen = !notifOpen;
    setNotifOpen(nextOpen);
    if (nextOpen && isAuthenticated) {
      try {
        const items = await notificationApi.getMyNotifications();
        setNotifications(items || []);
        setUnreadCount((items || []).filter((n) => !n.isRead).length);
      } catch {
        // ignore if notification-service offline
      }
    }
  };

  const handleMarkAsRead = async (id: number) => {
    try {
      const updated = await notificationApi.markAsRead(id);
      setNotifications((prev) => prev.map((n) => (n.id === id ? updated : n)));
      setUnreadCount((prev) => Math.max(0, prev - 1));
    } catch {
      // ignore
    }
  };

  const handleMarkAllRead = async () => {
    try {
      await notificationApi.markAllAsRead();
      setNotifications((prev) => prev.map((n) => ({ ...n, isRead: true })));
      setUnreadCount(0);
    } catch {
      // ignore
    }
  };

  const handleSignOut = async () => {
    try {
      await authApi.logout();
    } finally {
      dispatch(logout());
    }
  };

  return (
    <header className="sticky top-0 z-50 bg-[#0b0f19]/90 backdrop-blur-md border-b border-slate-800">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex items-center justify-between h-16 gap-4">
          {/* Logo */}
          <div
            onClick={() => onNavigate('home')}
            className="flex items-center gap-2.5 cursor-pointer group"
          >
            <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-rose-600 to-amber-500 flex items-center justify-center shadow-lg shadow-rose-500/20 group-hover:scale-105 transition-transform">
              <Ticket className="w-6 h-6 text-white transform -rotate-12" />
            </div>
            <div>
              <span className="text-xl font-bold tracking-tight bg-gradient-to-r from-white via-slate-100 to-rose-400 bg-clip-text text-transparent">
                Ticket<span className="text-rose-500">Flow</span>
              </span>
              <Badge variant="rose" className="hidden sm:inline-flex ml-2 text-[10px] tracking-wider uppercase font-semibold">
                TS + Redux
              </Badge>
            </div>
          </div>

          {/* Search bar */}
          <div className="hidden md:flex flex-1 max-w-md items-center relative">
            <Search className="w-4 h-4 text-slate-400 absolute left-3.5" />
            <input
              type="text"
              placeholder="Search for Movies, Events, Plays or Cinemas..."
              onFocus={() => onNavigate('home')}
              className="w-full bg-slate-900/90 text-sm text-slate-200 pl-10 pr-4 py-2 rounded-full border border-slate-800 focus:outline-none focus:border-rose-500 transition-colors placeholder:text-slate-500"
            />
          </div>

          {/* Right Controls */}
          <div className="flex items-center gap-3">
            {/* City Selector */}
            <div className="flex items-center gap-1.5 bg-slate-900 border border-slate-800 rounded-xl px-3 py-1.5 text-xs font-medium text-slate-300 hover:border-slate-700">
              <MapPin className="w-3.5 h-3.5 text-rose-500" />
              <select
                value={selectedCity}
                onChange={(e) => dispatch(setSelectedCity(e.target.value))}
                className="bg-transparent focus:outline-none cursor-pointer text-slate-200"
              >
                {availableCities.map((c) => (
                  <option key={c} value={c} className="bg-slate-900 text-slate-200">
                    {c}
                  </option>
                ))}
              </select>
            </div>

            {/* My Tickets Button */}
            <Button
              variant={currentPage === 'my-bookings' ? 'default' : 'outline'}
              size="sm"
              onClick={() => onNavigate('my-bookings')}
              className="relative flex items-center gap-1.5 text-xs font-semibold"
            >
              <Ticket className="w-3.5 h-3.5" />
              <span>My Tickets</span>
              {userBookings.length > 0 && (
                <span className="ml-1 px-1.5 py-0.2 bg-rose-500 text-white rounded-full text-[10px]">
                  {userBookings.length}
                </span>
              )}
            </Button>

            {/* Admin Console Button (ROLE_ADMIN only) */}
            {isAuthenticated && user?.role === 'ROLE_ADMIN' && (
              <Button
                variant={currentPage === 'admin' ? 'default' : 'outline'}
                size="sm"
                onClick={() => onNavigate('admin')}
                className="flex items-center gap-1.5 text-xs font-semibold border-amber-500/40 text-amber-300 hover:bg-amber-500/10"
              >
                <ShieldCheck className="w-3.5 h-3.5" />
                <span className="hidden sm:inline">Admin</span>
              </Button>
            )}

            {/* In-App Notification Bell (Authenticated Users) */}
            {isAuthenticated && user && (
              <div className="relative">
                <Button
                  variant="outline"
                  size="icon"
                  onClick={handleToggleNotifications}
                  className="relative h-8 w-8 rounded-xl"
                  title="Notifications"
                >
                  <Bell className="w-4 h-4 text-slate-300" />
                  {unreadCount > 0 && (
                    <span className="absolute -top-1 -right-1 px-1.5 min-w-[16px] h-4 bg-rose-500 text-white rounded-full text-[10px] font-bold flex items-center justify-center">
                      {unreadCount}
                    </span>
                  )}
                </Button>

                {notifOpen && (
                  <div className="absolute right-0 mt-2 w-80 bg-slate-900 border border-slate-800 rounded-2xl shadow-2xl overflow-hidden z-50">
                    <div className="px-4 py-3 border-b border-slate-800 flex items-center justify-between">
                      <span className="text-xs font-bold text-white">Notifications</span>
                      {unreadCount > 0 && (
                        <button
                          type="button"
                          onClick={handleMarkAllRead}
                          className="text-[11px] text-rose-400 hover:text-rose-300 flex items-center gap-1"
                        >
                          <CheckCheck className="w-3.5 h-3.5" />
                          <span>Mark all read</span>
                        </button>
                      )}
                    </div>
                    <div className="max-h-72 overflow-y-auto divide-y divide-slate-800/80">
                      {notifications.length === 0 ? (
                        <div className="p-6 text-center text-xs text-slate-500">
                          No notifications yet.
                        </div>
                      ) : (
                        notifications.map((n) => (
                          <div
                            key={n.id}
                            onClick={() => !n.isRead && handleMarkAsRead(n.id)}
                            className={`p-3 text-xs cursor-pointer transition-colors ${
                              n.isRead ? 'bg-slate-900/50 text-slate-400' : 'bg-rose-950/20 text-slate-200 hover:bg-slate-800/60'
                            }`}
                          >
                            <div className="flex items-center justify-between gap-2">
                              <span className="font-semibold line-clamp-1">{n.subject}</span>
                              {!n.isRead && <span className="w-2 h-2 rounded-full bg-rose-500 flex-shrink-0" />}
                            </div>
                            <p className="text-[11px] text-slate-400 mt-1 line-clamp-2">{n.messageBody}</p>
                          </div>
                        ))
                      )}
                    </div>
                  </div>
                )}
              </div>
            )}

            {/* Auth Profile / Sign In */}
            {isAuthenticated && user ? (
              <div className="flex items-center gap-2 pl-1 border-l border-slate-800">
                <div className="flex items-center gap-2 bg-slate-900 border border-slate-800 rounded-xl px-2.5 py-1.5 shadow-sm">
                  <div className="w-6 h-6 rounded-full bg-gradient-to-tr from-rose-500 to-amber-500 flex items-center justify-center text-white font-bold text-[11px]">
                    {user.fullName ? user.fullName.charAt(0).toUpperCase() : 'U'}
                  </div>
                  <span className="text-xs font-semibold text-slate-200 hidden sm:inline max-w-[110px] truncate">
                    {user.fullName || user.email}
                  </span>
                </div>
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={handleSignOut}
                  className="h-8 px-2 text-slate-400 hover:text-rose-400 hover:bg-rose-500/10"
                  title="Sign Out"
                >
                  <LogOut className="w-4 h-4" />
                </Button>
              </div>
            ) : (
              <Button
                size="sm"
                onClick={() => dispatch(openAuthModal('login'))}
                className="bg-gradient-to-r from-rose-600 to-rose-500 hover:from-rose-500 hover:to-rose-400 text-white text-xs font-semibold px-3.5 shadow-md shadow-rose-600/20"
              >
                <LogIn className="w-3.5 h-3.5 mr-1.5" />
                <span>Sign In</span>
              </Button>
            )}
          </div>
        </div>
      </div>
    </header>
  );
}
