/* CommuteMate: small display helpers shared by the view and modals */

export const PHONE_PATTERN = '^(\\+?88)?01[3-9][0-9]{8}$';
export const PHONE_HINT = 'Bangladeshi mobile number, e.g. 01712345678';

/** "08:15" -> "8:15 AM" */
export const formatTime = (hhmm) => {
  if (!hhmm) return '';
  const [h, m] = hhmm.split(':').map(Number);
  const suffix = h >= 12 ? 'PM' : 'AM';
  return `${h % 12 === 0 ? 12 : h % 12}:${String(m).padStart(2, '0')} ${suffix}`;
};

const ymd = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

/** "Today" / "Tomorrow" / "Mon, 14 Dec" */
export const formatRideDay = (isoDate) => {
  const today = new Date();
  const tomorrow = new Date();
  tomorrow.setDate(today.getDate() + 1);
  if (isoDate === ymd(today)) return 'Today';
  if (isoDate === ymd(tomorrow)) return 'Tomorrow';
  return new Date(`${isoDate}T00:00:00`).toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short' });
};

/** Today's date as "yyyy-MM-dd", for the date picker's minimum */
export const todayIso = () => ymd(new Date());

export const formatFare = (fare) => (Number(fare) === 0 ? 'Free' : `৳${Number(fare).toLocaleString('en-US')}/person`);

export const formatDateTime = (iso) =>
  iso ? new Date(iso).toLocaleString('en-GB', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' }) : '';
