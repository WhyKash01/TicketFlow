import React from 'react';
import { Lock, Check } from 'lucide-react';
import { Seat } from '@/types/models';

interface SeatMapProps {
  seats: Seat[];
  selectedSeatIds: number[];
  onToggleSeat: (seat: Seat) => void;
}

export default function SeatMap({ seats, selectedSeatIds, onToggleSeat }: SeatMapProps) {
  // Group seats by rowName and sort rows Front -> Back using rowOrder
  const rowsMap = seats.reduce<Record<string, Seat[]>>((acc, seat) => {
    if (!acc[seat.rowName]) acc[seat.rowName] = [];
    acc[seat.rowName].push(seat);
    return acc;
  }, {});

  const rowKeys = Object.keys(rowsMap).sort((a, b) => {
    const orderA = Math.min(...rowsMap[a].map((s) => s.rowOrder ?? 999));
    const orderB = Math.min(...rowsMap[b].map((s) => s.rowOrder ?? 999));
    if (orderA !== orderB) return orderA - orderB;
    return a.localeCompare(b);
  });

  const allCols = seats.map((s) => s.colIndex);
  const minCol = allCols.length > 0 ? Math.min(...allCols) : 1;
  const maxCol = allCols.length > 0 ? Math.max(...allCols) : 12;
  const colRange = Array.from({ length: maxCol - minCol + 1 }, (_, idx) => minCol + idx);

  // Build dynamic tier legend from actual seat data
  const tierLegendMap = new Map<string, { label: string; price: number; tier: string }>();
  for (const seat of seats) {
    const label = seat.tierLabel || seat.tier;
    if (!tierLegendMap.has(label)) {
      tierLegendMap.set(label, { label, price: seat.price, tier: seat.tier });
    }
  }
  const tierLegend = Array.from(tierLegendMap.values()).sort((a, b) => a.price - b.price);

  return (
    <div className="w-full flex flex-col items-center">
      {/* Cinema Screen with curve & ambient lighting */}
      <div className="w-full max-w-2xl mb-10 flex flex-col items-center">
        <div className="cinema-screen w-full h-10 mb-2"></div>
        <p className="text-[11px] font-medium tracking-widest uppercase text-slate-400">
          All eyes this way please • Screen
        </p>
      </div>

      {/* Seat Matrix */}
      <div className="w-full max-w-5xl overflow-x-auto pb-6">
        <div className="min-w-fit mx-auto flex flex-col gap-2 items-center px-2">
          {rowKeys.map((rowName, rowIdx) => {
            const rowSeats = [...rowsMap[rowName]].sort((a, b) => a.colIndex - b.colIndex);
            const rowSeatByCol = new Map(rowSeats.map((s) => [s.colIndex, s]));
            const levelName = rowSeats[0]?.levelName || 'Main';
            const prevLevelName = rowIdx > 0 ? rowsMap[rowKeys[rowIdx - 1]][0]?.levelName || 'Main' : levelName;
            const showLevelDivider = rowIdx > 0 && levelName !== prevLevelName;
            const hasWalkwayAfter = rowSeats.some((s) => s.hasWalkwayAfter);

            return (
              <React.Fragment key={rowName}>
                {showLevelDivider && (
                  <div className="w-full my-3 pt-2 border-t-2 border-dashed border-amber-500/40 text-center">
                    <span className="text-[10px] font-bold uppercase tracking-widest text-amber-400 bg-slate-900 px-3 py-0.5 rounded-full border border-amber-500/30">
                      {levelName} Level
                    </span>
                  </div>
                )}

                <div className="flex items-center gap-2">
                  {/* Row Letter Left */}
                  <span className="w-7 text-center text-xs font-bold text-slate-400 shrink-0">
                    {rowName}
                  </span>

                  {/* Seat buttons + dynamic voids/aisles */}
                  <div className="flex items-center gap-1.5">
                    {colRange.map((col) => {
                      const seat = rowSeatByCol.get(col);
                      if (!seat) {
                        return (
                          <div
                            key={`void-${rowName}-${col}`}
                            className="w-7 h-7 shrink-0"
                            aria-hidden="true"
                          />
                        );
                      }

                      const isSelected = selectedSeatIds.includes(seat.id);
                      const isBooked = seat.status === 'BOOKED';
                      const isLocked = seat.status === 'LOCKED';
                      const widthPx = Math.round((seat.seatWidth ?? 1) * 28);
                      const tierDisplay = seat.tierLabel || seat.tier;

                      let seatStyle =
                        'bg-slate-800 text-slate-300 border-slate-700 hover:border-rose-400 hover:bg-slate-700 cursor-pointer';

                      if (isSelected) {
                        seatStyle =
                          'bg-rose-600 text-white border-rose-500 shadow-md shadow-rose-600/40 scale-105 cursor-pointer';
                      } else if (isBooked) {
                        seatStyle =
                          'bg-slate-900/60 text-slate-600 border-slate-900 cursor-not-allowed opacity-40';
                      } else if (isLocked) {
                        seatStyle =
                          'bg-amber-950/80 text-amber-300 border-amber-600/60 animate-seat-lock cursor-not-allowed';
                      } else if (seat.tier === 'VIP') {
                        seatStyle =
                          'bg-amber-950/40 text-amber-200 border-amber-500/50 hover:border-rose-400 hover:bg-slate-700 cursor-pointer';
                      } else if (seat.tier === 'PLATINUM') {
                        seatStyle =
                          'bg-slate-800 text-slate-200 border-rose-500/40 hover:border-rose-400 hover:bg-slate-700 cursor-pointer';
                      } else if (seat.tier === 'GOLD') {
                        seatStyle =
                          'bg-slate-800 text-slate-200 border-amber-500/30 hover:border-amber-400 hover:bg-slate-700 cursor-pointer';
                      }

                      return (
                        <button
                          key={seat.id}
                          type="button"
                          disabled={isBooked || isLocked}
                          onClick={() => onToggleSeat(seat)}
                          style={{ width: `${widthPx}px` }}
                          title={`${seat.seatNumber} (${tierDisplay}${seat.isAccessible ? ' • Accessible' : ''}) - ₹${seat.price} [${seat.status}]`}
                          className={`h-7 rounded-t-lg rounded-b-sm border text-[11px] font-semibold flex items-center justify-center transition-all shrink-0 ${seatStyle}`}
                        >
                          {isSelected ? (
                            <Check className="w-3.5 h-3.5" />
                          ) : isLocked ? (
                            <Lock className="w-3 h-3 text-amber-400" />
                          ) : seat.isAccessible ? (
                            <span aria-label="Wheelchair Accessible">♿</span>
                          ) : (
                            seat.colIndex
                          )}
                        </button>
                      );
                    })}
                  </div>

                  {/* Row Letter Right */}
                  <span className="w-7 text-center text-xs font-bold text-slate-400 shrink-0">
                    {rowName}
                  </span>
                </div>

                {hasWalkwayAfter && (
                  <div className="w-full h-3 my-1 border-b border-dashed border-slate-800/80 flex items-center justify-center">
                    <span className="text-[9px] uppercase tracking-widest text-slate-600 bg-slate-950 px-2">
                      Walkway
                    </span>
                  </div>
                )}
              </React.Fragment>
            );
          })}
        </div>
      </div>

      {/* Seat Status Legend */}
      <div className="flex flex-wrap items-center justify-center gap-6 mt-6 pt-4 border-t border-slate-800 text-xs text-slate-300">
        <div className="flex items-center gap-2">
          <div className="w-4 h-4 rounded-t-sm bg-slate-800 border border-slate-700" />
          <span>Available</span>
        </div>
        <div className="flex items-center gap-2">
          <div className="w-4 h-4 rounded-t-sm bg-rose-600 border border-rose-500 shadow-sm" />
          <span>Selected</span>
        </div>
        <div className="flex items-center gap-2">
          <div className="w-4 h-4 rounded-t-sm bg-amber-950/80 border border-amber-500/80 flex items-center justify-center">
            <Lock className="w-2.5 h-2.5 text-amber-400" />
          </div>
          <span className="text-amber-300">Locked (Redis TTL)</span>
        </div>
        <div className="flex items-center gap-2">
          <div className="w-4 h-4 rounded-t-sm bg-slate-900 border border-slate-800 opacity-50" />
          <span className="text-slate-500">Reserved / Sold</span>
        </div>
      </div>

      {/* Dynamic Tier Price Legend */}
      {tierLegend.length > 0 && (
        <div className="flex flex-wrap items-center justify-center gap-4 mt-3 text-[11px] font-medium text-slate-400">
          {tierLegend.map((item, idx) => (
            <React.Fragment key={item.label}>
              {idx > 0 && <span>•</span>}
              <span>
                <strong
                  className={
                    item.tier === 'VIP'
                      ? 'text-amber-300'
                      : item.tier === 'PLATINUM'
                        ? 'text-rose-400'
                        : item.tier === 'GOLD'
                          ? 'text-amber-400'
                          : 'text-slate-300'
                  }
                >
                  {item.label} ₹{item.price}
                </strong>
              </span>
            </React.Fragment>
          ))}
        </div>
      )}
    </div>
  );
}
