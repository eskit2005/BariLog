import { useCallback, useEffect, useState } from 'react';
import { getMarketplaceActivity } from '../services/api';

/* =============================================================================
   Notification counts for the Community Marketplace (residents)
   - browse: new tutor requests / furniture posted by other residents since I last opened Browse
   - mine:   events on my items since I last opened "My Listings & Bookings"
             (tutor applied, item booked, selected / not selected, booked item sold)
   ============================================================================= */

export const MARKETPLACE_CHANGED = 'barilog:marketplace-changed';
const REFRESH_MS = 30000;
const NEW_POST_TYPES = ['NEW_TUTOR_REQUEST', 'NEW_FURNITURE'];

export const isNewPostEvent = (e) => NEW_POST_TYPES.includes(e.type);

const seenKey = (userId, section) => `barilog_marketplace_seen_${section}_${userId}`;

export const readSeen = (userId, section = 'mine') => {
  try {
    return Number(localStorage.getItem(seenKey(userId, section))) || 0;
  } catch {
    return 0;
  }
};

/** Call when the resident opens a section: 'browse' or 'mine' */
export const markMarketplaceSeen = (userId, section = 'mine') => {
  if (!userId) return;
  try {
    localStorage.setItem(seenKey(userId, section), String(Date.now()));
  } catch {
    /* storage unavailable: the count simply resets */
  }
  window.dispatchEvent(new Event(MARKETPLACE_CHANGED));
};

export default function useMarketplaceBadge(user) {
  const [counts, setCounts] = useState({ browse: 0, mine: 0, total: 0 });
  const userId = user?.id;
  const isResident = user?.role === 'RESIDENT';

  const refresh = useCallback(async () => {
    if (!userId || !isResident) {
      setCounts({ browse: 0, mine: 0, total: 0 });
      return;
    }
    try {
      const events = (await getMarketplaceActivity()) || [];
      const browseSeen = readSeen(userId, 'browse');
      const mineSeen = readSeen(userId, 'mine');
      let browse = 0;
      let mine = 0;
      events.forEach((e) => {
        if (!e.at) return;
        const t = new Date(e.at).getTime();
        if (isNewPostEvent(e)) {
          if (t > browseSeen) browse += 1;
        } else if (t > mineSeen) {
          mine += 1;
        }
      });
      setCounts({ browse, mine, total: browse + mine });
    } catch {
      /* keep the last known counts */
    }
  }, [userId, isResident]);

  useEffect(() => {
    refresh();
    const timer = setInterval(refresh, REFRESH_MS);
    window.addEventListener(MARKETPLACE_CHANGED, refresh);
    return () => {
      clearInterval(timer);
      window.removeEventListener(MARKETPLACE_CHANGED, refresh);
    };
  }, [refresh]);

  return counts;
}
