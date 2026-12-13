import { useCallback, useEffect, useState } from 'react';
import { getCommuteActivity } from '../services/api';

/* =============================================================================
   CommuteMate notification count
   Counts events since the user last opened the CommuteMate page.
   Residents:
   - NEW_RIDE:          another resident posted a ride
   - SEAT_BOOKED:       someone booked a seat on my ride
   - BOOKING_CANCELLED: a passenger cancelled their seat on my ride
   - RIDE_CANCELLED:    the driver cancelled a ride I booked
   Managers:
   - RIDE_AWAITING_CONFIRMATION: a driver ended a ride; press Done to confirm it
   ============================================================================= */

export const COMMUTEMATE_CHANGED = 'barilog:commutemate-changed';
const REFRESH_MS = 30000;

const seenKey = (userId) => `barilog_commutemate_seen_${userId}`;

export const readCommuteSeen = (userId) => {
  try {
    return Number(localStorage.getItem(seenKey(userId))) || 0;
  } catch {
    return 0;
  }
};

/** Call when the resident opens the CommuteMate page */
export const markCommuteSeen = (userId) => {
  if (!userId) return;
  try {
    localStorage.setItem(seenKey(userId), String(Date.now()));
  } catch {
    /* storage unavailable: the count simply resets */
  }
  window.dispatchEvent(new Event(COMMUTEMATE_CHANGED));
};

export default function useCommuteMateBadge(user) {
  const [count, setCount] = useState(0);
  const userId = user?.id;
  const canSee = ['RESIDENT', 'MANAGER', 'ADMIN'].includes(user?.role);

  const refresh = useCallback(async () => {
    if (!userId || !canSee) {
      setCount(0);
      return;
    }
    try {
      const events = (await getCommuteActivity()) || [];
      const seen = readCommuteSeen(userId);
      setCount(events.filter((e) => e.at && new Date(e.at).getTime() > seen).length);
    } catch {
      /* keep the last known count */
    }
  }, [userId, canSee]);

  useEffect(() => {
    refresh();
    const timer = setInterval(refresh, REFRESH_MS);
    window.addEventListener(COMMUTEMATE_CHANGED, refresh);
    return () => {
      clearInterval(timer);
      window.removeEventListener(COMMUTEMATE_CHANGED, refresh);
    };
  }, [refresh]);

  return count;
}
