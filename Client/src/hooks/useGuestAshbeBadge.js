import { useCallback, useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { getGuestPasses } from '../services/api';

/* =============================================================================
   Sidebar notification count for Guest Ashbe
   - Manager/Admin: requests waiting for approval
   - Security:      approved guests expected today who have not arrived yet
   - Resident:      approvals/denials received since they last opened Guest Ashbe
   ============================================================================= */

export const GUEST_PASSES_CHANGED = 'barilog:guest-passes-changed';

const ROLES = ['RESIDENT', 'MANAGER', 'ADMIN', 'SECURITY'];
const REFRESH_MS = 30000;

const seenKey = (userId) => `barilog_guests_seen_${userId}`;
const readSeen = (userId) => {
  try {
    return Number(localStorage.getItem(seenKey(userId))) || 0;
  } catch {
    return 0;
  }
};
const writeSeen = (userId) => {
  try {
    localStorage.setItem(seenKey(userId), String(Date.now()));
  } catch {
    /* storage unavailable: the badge simply resets */
  }
};

const todayISO = () => {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
};

const countFor = (role, passes, userId, onPage) => {
  if (role === 'MANAGER' || role === 'ADMIN') {
    return passes.filter((p) => p.status === 'PENDING').length;
  }
  if (role === 'SECURITY') {
    const today = todayISO();
    return passes.filter((p) => p.status === 'APPROVED' && !p.expired && p.visitDate === today).length;
  }
  if (onPage) {
    writeSeen(userId);
    return 0;
  }
  const seen = readSeen(userId);
  return passes.filter(
    (p) => (p.status === 'APPROVED' || p.status === 'DENIED') && p.decidedAt && new Date(p.decidedAt).getTime() > seen
  ).length;
};

export default function useGuestAshbeBadge(user) {
  const [count, setCount] = useState(0);
  const location = useLocation();
  const role = user?.role;
  const userId = user?.id;
  const onPage = location.pathname.startsWith('/guests');

  const refresh = useCallback(async () => {
    if (!userId || !ROLES.includes(role)) {
      setCount(0);
      return;
    }
    try {
      const passes = (await getGuestPasses()) || [];
      setCount(countFor(role, passes, userId, onPage));
    } catch {
      /* keep the last known count if the request fails */
    }
  }, [userId, role, onPage]);

  useEffect(() => {
    refresh();
    const timer = setInterval(refresh, REFRESH_MS);
    window.addEventListener(GUEST_PASSES_CHANGED, refresh);
    return () => {
      clearInterval(timer);
      window.removeEventListener(GUEST_PASSES_CHANGED, refresh);
    };
  }, [refresh]);

  return count;
}
