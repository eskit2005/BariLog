import { useEffect, useState } from 'react';
import { getUnreadNotificationCount } from '../services/api';

export const NOTIFICATIONS_UPDATED_EVENT = 'barilog:notifications-updated';

export const emitNotificationsUpdated = () => {
  window.dispatchEvent(new CustomEvent(NOTIFICATIONS_UPDATED_EVENT));
};

export default function useNotificationBadge(user) {
  const [count, setCount] = useState(0);

  useEffect(() => {
    if (!user) {
      setCount(0);
      return undefined;
    }
    let cancelled = false;
    const refresh = () => {
      getUnreadNotificationCount()
        .then((res) => {
          if (!cancelled) setCount(res?.unreadCount ?? 0);
        })
        .catch(() => {});
    };

    refresh();
    const timer = setInterval(refresh, 30000);
    window.addEventListener(NOTIFICATIONS_UPDATED_EVENT, refresh);
    return () => {
      cancelled = true;
      clearInterval(timer);
      window.removeEventListener(NOTIFICATIONS_UPDATED_EVENT, refresh);
    };
  }, [user]);

  return count;
}
