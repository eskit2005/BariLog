const API_BASE = '/api';

let memoryToken = localStorage.getItem('barilog_token') || null;

let sessionVersion = 0;
let refreshPromise = null;
const persistToken = (token) => {
  memoryToken = token;
  if (token) {
    localStorage.setItem('barilog_token', token);
  } else {
    localStorage.removeItem('barilog_token');
  }
};

export const setAuthToken = (token) => {
  sessionVersion++;
  persistToken(token);
};
export const getAuthToken = () => memoryToken;

async function refreshAccessToken() {
  if (!refreshPromise) {
    refreshPromise = fetch(`${API_BASE}/auth/refresh`, {method: 'GET', credentials: 'include'})
      .then(async response => response.ok ? (await response.json()).accessToken : null)
      .finally(() => { refreshPromise = null; });
  }
  return refreshPromise;
}

async function fetchWithAuth(endpoint, options = {}) {
  const requestSession = sessionVersion;
  const headers = {
    ...(options.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
    ...(options.headers || {}),
  };

  if (memoryToken) {
    headers['Authorization'] = `Bearer ${memoryToken}`;
  }

  let response = await fetch(`${API_BASE}${endpoint}`, {
    ...options,
    headers,
    credentials: 'include',
  });

  if (response.status === 401 && !endpoint.includes('/auth/login') && !endpoint.includes('/auth/refresh')) {
    // Attempt refresh
    try {
      const accessToken = await refreshAccessToken();
      if (options.signal?.aborted || sessionVersion !== requestSession) throw new DOMException('Aborted', 'AbortError');
      if (accessToken) {
        persistToken(accessToken);
        headers['Authorization'] = `Bearer ${accessToken}`;
        response = await fetch(`${API_BASE}${endpoint}`, { ...options, headers, credentials: 'include' });
      } else {
        if (sessionVersion === requestSession) setAuthToken(null);
      }
    } catch (error) {
      if (error.name === 'AbortError') throw error;
      if (sessionVersion === requestSession) setAuthToken(null);
    }
  }

  if (!response.ok) {
    const errorData = await response.json().catch(() => ({}));
    let defaultMsg = 'API request failed';
    if (response.status === 401) {
      defaultMsg = 'Your session has expired. Please sign in again.';
    } else if (response.status === 403) {
      defaultMsg = 'Access denied. You do not have permission for this request.';
    } else if (response.status === 404) {
      defaultMsg = 'The requested resource was not found.';
    } else if (response.status >= 500) {
      defaultMsg = 'Server encountered an error. Please try again.';
    }
    throw {
      status: response.status,
      message: errorData.message || (errorData.errors ? errorData.errors.join(', ') : defaultMsg),
      errors: errorData.errors || [],
    };
  }

  return response;
}

export async function apiFetch(endpoint, options = {}) {
  const response = await fetchWithAuth(endpoint, options);
  if (response.status === 204) return null;
  return response.json();
}

export async function apiDownload(endpoint, fallbackFilename = 'statement') {
  const response = await fetchWithAuth(endpoint, { method: 'GET' });
  const disposition = response.headers.get('Content-Disposition') || '';
  const match = disposition.match(/filename="([^"]+)"/);
  const filename = match ? match[1] : fallbackFilename;
  const blob = await response.blob();
  return { blob, filename };
}

// ----------------- Auth API -----------------
export const login = async (email, password) => {
  const data = await apiFetch('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  });
  setAuthToken(data.accessToken);
  return data;
};

export const register = (payload) =>
  apiFetch('/users/register', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const getUsers = () => apiFetch('/users');

export const fetchMe = () => apiFetch('/auth/me');

export const logout = async () => {
  try {
    await apiFetch('/auth/logout', { method: 'DELETE' });
  } catch (err) {
    console.warn('Backend logout failed or was unreachable', err);
  } finally {
    setAuthToken(null);
  }
};

// ----------------- Building API -----------------
export const getBuildings = () => apiFetch('/buildings');

export const getBuilding = (id) => {
  if (!id || id === 'null') throw new Error('Building ID is required');
  return apiFetch(`/buildings/${id}`);
};

export const createBuilding = (payload) =>
  apiFetch('/buildings', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const getFloors = (buildingId) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  return apiFetch(`/buildings/${buildingId}/floors`);
};

export const addFloor = (buildingId, payload) => {
  if (!buildingId || buildingId === 'null') throw new Error('Building ID is required');
  return apiFetch(`/buildings/${buildingId}/floors`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
};

export const getOccupancyStats = (buildingId) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve(null);
  return apiFetch(`/buildings/${buildingId}/occupancy-stats`);
};

// ----------------- Apartment API (Feature 01) -----------------
export const getApartments = (params = {}) => {
  const query = new URLSearchParams();
  if (params.buildingId && params.buildingId !== 'null') query.append('buildingId', params.buildingId);
  if (params.floorId && params.floorId !== 'null') query.append('floorId', params.floorId);
  if (params.status && params.status !== 'ALL') query.append('status', params.status);
  if (params.residentId && params.residentId !== 'null') query.append('residentId', params.residentId);
  if (params.ownerId && params.ownerId !== 'null') query.append('ownerId', params.ownerId);

  const qs = query.toString();
  return apiFetch(`/apartments${qs ? `?${qs}` : ''}`);
};

export const getApartment = (id) => {
  if (!id || id === 'null') throw new Error('Apartment ID is required');
  return apiFetch(`/apartments/${id}`);
};

export const createApartment = (payload) =>
  apiFetch('/apartments', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateApartment = (id, payload) => {
  if (!id || id === 'null') throw new Error('Apartment ID is required');
  return apiFetch(`/apartments/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
};

export const updateOccupancy = (id, payload) => {
  if (!id || id === 'null') throw new Error('Apartment ID is required');
  return apiFetch(`/apartments/${id}/occupancy`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });
};

export const getOccupancyHistory = (id) => {
  if (!id || id === 'null') return Promise.resolve([]);
  return apiFetch(`/apartments/${id}/history`);
};

export const deleteApartment = (id) => {
  if (!id || id === 'null') throw new Error('Apartment ID is required');
  return apiFetch(`/apartments/${id}`, {
    method: 'DELETE',
  });
};

// ----------------- Service Charges API (Feature 05) -----------------
export const getChargeRules = (buildingId) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  return apiFetch(`/charge-rules?buildingId=${buildingId}`);
};

export const createChargeRule = (payload) =>
  apiFetch('/charge-rules', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const setChargeRuleActive = (id, value) =>
  apiFetch(`/charge-rules/${id}/active?value=${value}`, {
    method: 'PATCH',
  });

export const deleteChargeRule = (id) =>
  apiFetch(`/charge-rules/${id}`, {
    method: 'DELETE',
  });

export const generateServiceCharges = (buildingId, month) =>
  apiFetch('/service-charges/generate', {
    method: 'POST',
    body: JSON.stringify({ buildingId, month }),
  });

export const getServiceCharges = (buildingId, month) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId });
  if (month) query.append('month', month);
  return apiFetch(`/service-charges?${query.toString()}`);
};

export const getMyServiceCharges = () => apiFetch('/service-charges/my');

// ----------------- Bill Payment & Receipt API (Feature 06) -----------------
export const payServiceChargeOnline = (id, payload) =>
  apiFetch(`/service-charges/${id}/pay-online`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const submitManualPayment = (id, formData) =>
  apiFetch(`/service-charges/${id}/manual-payment`, {
    method: 'POST',
    body: formData,
  });

export const recordOfflinePayment = (id, payload) =>
  apiFetch(`/service-charges/${id}/record-payment`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const getPendingPayments = (buildingId) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  return apiFetch(`/payments/pending?buildingId=${buildingId}`);
};

export const verifyBillPayment = (paymentId, payload) =>
  apiFetch(`/payments/${paymentId}/verify`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const downloadPaymentSlip = (paymentId, fallbackFilename = 'payment-slip') =>
  apiDownload(`/payments/${paymentId}/slip`, fallbackFilename);

export const downloadPaymentReceiptPdf = (paymentId, fallbackFilename = 'barilog-receipt.pdf') =>
  apiDownload(`/payments/${paymentId}/receipt/pdf`, fallbackFilename);

// ----------------- Residency & Tenancy API (Feature 02) -----------------
export const getResidentProfiles = (buildingId) => {
  const qs = buildingId && buildingId !== 'null' ? `?buildingId=${buildingId}` : '';
  return apiFetch(`/residents${qs}`);
};

export const getResidentProfile = (id) => {
  if (!id || id === 'null') throw new Error('Resident profile ID is required');
  return apiFetch(`/residents/${id}`);
};

export const createResidentProfile = (payload) =>
  apiFetch('/residents', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateResidentProfile = (id, payload) => {
  if (!id || id === 'null') throw new Error('Resident profile ID is required');
  return apiFetch(`/residents/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
};

export const getTenancies = (params = {}) => {
  const query = new URLSearchParams();
  if (params.buildingId && params.buildingId !== 'null') query.append('buildingId', params.buildingId);
  if (params.apartmentId && params.apartmentId !== 'null') query.append('apartmentId', params.apartmentId);
  if (params.residentProfileId && params.residentProfileId !== 'null') query.append('residentProfileId', params.residentProfileId);
  if (params.status && params.status !== 'ALL') query.append('status', params.status);
  const qs = query.toString();
  return apiFetch(`/tenancies${qs ? `?${qs}` : ''}`);
};

export const getTenancy = (id) => {
  if (!id || id === 'null') throw new Error('Tenancy ID is required');
  return apiFetch(`/tenancies/${id}`);
};

export const createTenancy = (payload) =>
  apiFetch('/tenancies', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateTenancy = (id, payload) => {
  if (!id || id === 'null') throw new Error('Tenancy ID is required');
  return apiFetch(`/tenancies/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
};

export const scheduleTenancyInspections = (id, payload) => {
  if (!id || id === 'null') throw new Error('Tenancy ID is required');
  return apiFetch(`/tenancies/${id}/inspections`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });
};

export const terminateTenancy = (id, payload) => {
  if (!id || id === 'null') throw new Error('Tenancy ID is required');
  return apiFetch(`/tenancies/${id}/terminate`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
};

// Resident directory and building assignments
export const getDirectoryBuildings = (options = {}) => apiFetch('/directory/buildings', options);
export const getDirectoryPreferences = (options = {}) => apiFetch('/directory/me/preferences', options);
export const updateDirectoryPreferences = (payload, options = {}) => apiFetch('/directory/me/preferences', {...options, method:'PUT', body:JSON.stringify(payload)});
export const getMyEmergencyDetails = (options = {}) => apiFetch('/directory/me/emergency', options);
export const updateMyEmergencyDetails = (payload, options = {}) => apiFetch('/directory/me/emergency', {...options, method:'PUT', body:JSON.stringify(payload)});
export const updateMyPhoneNumber = (phoneNumber, options = {}) => apiFetch('/directory/me/phone', {...options, method:'PUT', body:JSON.stringify({ phoneNumber })});
const directoryPath = (buildingId) => {
  if (!Number.isInteger(Number(buildingId)) || Number(buildingId) < 1) throw new Error('A valid building is required');
  return `/buildings/${Number(buildingId)}`;
};
const accountId = (id) => {
  if (!Number.isInteger(Number(id)) || Number(id) < 1) throw new Error('A valid account ID is required');
  return Number(id);
};
export const getResidentDirectory = (id, options = {}) => apiFetch(`${directoryPath(id)}/directory`, options);
export const getResidentEmergency = (id, residentId, options = {}) => apiFetch(`${directoryPath(id)}/directory/${accountId(residentId)}/emergency`, options);
export const updateResidentEmergency = (id, residentId, payload, options = {}) => apiFetch(`${directoryPath(id)}/directory/${accountId(residentId)}/emergency`, {...options, method:'PUT', body:JSON.stringify(payload)});
export const getSecurityAssignments = (id, options = {}) => apiFetch(`${directoryPath(id)}/security-assignments`, options);
export const assignBuildingSecurity = (id, guardId, options = {}) => apiFetch(`${directoryPath(id)}/security-assignments/${accountId(guardId)}`, {...options, method:'PUT'});
export const revokeBuildingSecurity = (id, guardId, options = {}) => apiFetch(`${directoryPath(id)}/security-assignments/${accountId(guardId)}`, {...options, method:'DELETE'});
export const assignBuildingManager = (id, managerId, options = {}) => apiFetch(`${directoryPath(id)}/manager`, {...options, method:'PUT', body:JSON.stringify({managerId:accountId(managerId)})});

// ----------------- Guest Ashbe API (visitor pre-approval & gate entry) -----------------
export const getGuestPasses = () => apiFetch('/guest-passes');

export const createGuestPass = (payload) =>
  apiFetch('/guest-passes', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const decideGuestPass = (id, payload) =>
  apiFetch(`/guest-passes/${id}/decision`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const cancelGuestPass = (id) =>
  apiFetch(`/guest-passes/${id}/cancel`, {
    method: 'PATCH',
  });

export const verifyGuestCode = (code) =>
  apiFetch('/guest-passes/verify', {
    method: 'POST',
    body: JSON.stringify({ code }),
  });

// ----------------- Maintenance Tickets & SLA API (Features 09 & 10) -----------------
export const getMaintenanceTickets = ({ overdueOnly = false, escalatedOnly = false } = {}) => {
  const params = new URLSearchParams();
  if (overdueOnly) params.set('overdueOnly', 'true');
  if (escalatedOnly) params.set('escalatedOnly', 'true');
  const qs = params.toString();
  return apiFetch(`/maintenance/tickets${qs ? `?${qs}` : ''}`);
};

export const createMaintenanceTicket = (payload) =>
  apiFetch('/maintenance/tickets', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateMaintenanceTicketStatus = (id, payload) =>
  apiFetch(`/maintenance/tickets/${id}/status`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const deleteMaintenanceTicket = (id) =>
  apiFetch(`/maintenance/tickets/${id}`, {
    method: 'DELETE',
  });

export const uploadMaintenancePhoto = (id, formData) =>
  apiFetch(`/maintenance/tickets/${id}/photos`, {
    method: 'POST',
    body: formData,
  });

export const fetchMaintenancePhoto = (ticketId, photoId) =>
  apiDownload(`/maintenance/tickets/${ticketId}/photos/${photoId}?inline=true`, 'photo');

export const getMaintenanceStaff = () => apiFetch('/maintenance/staff');

export const updateMaintenanceTicketSla = (id, slaDeadline) =>
  apiFetch(`/maintenance/tickets/${id}/sla`, {
    method: 'PATCH',
    body: JSON.stringify({ slaDeadline }),
  });

export const escalateMaintenanceTicket = (id, note) =>
  apiFetch(`/maintenance/tickets/${id}/escalate`, {
    method: 'POST',
    body: JSON.stringify({ note }),
  });

export const escalateOverdueTickets = () =>
  apiFetch('/maintenance/tickets/escalate-overdue', { method: 'POST' });

// ----------------- Parcel Register API (Feature 15 - parcels & deliveries) -----------------
export const getParcels = () => apiFetch('/parcels');

// Security only: flats with a current resident in the guard's assigned buildings
export const getParcelUnits = () => apiFetch('/parcels/units');

export const logParcel = (payload) =>
  apiFetch('/parcels', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

// Security only: the resident's 4-digit pickup code marks the parcel collected
export const collectParcel = (code) =>
  apiFetch('/parcels/collect', {
    method: 'POST',
    body: JSON.stringify({ code }),
  });

// ----------------- Incident Reporting API (Feature 17 - incidents) -----------------
export const getIncidents = () => apiFetch('/incidents');

export const reportIncident = (payload) =>
  apiFetch('/incidents', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

// Managers/admins only: marks an incident of a managed building as resolved
export const resolveIncident = (id, resolutionNote) =>
  apiFetch(`/incidents/${id}/resolve`, {
    method: 'PATCH',
    body: JSON.stringify({ resolutionNote }),
  });

// ----------------- Financial Transparency API (Feature 08) -----------------
const buildTransparencyQuery = ({ buildingId, period = 'MONTHLY', month, year }) => {
  const params = new URLSearchParams({ buildingId: String(buildingId), period });
  if (period === 'MONTHLY' && month) params.set('month', month);
  if (period === 'ANNUAL' && year) params.set('year', String(year));
  return params.toString();
};

export const getFinancialTransparency = (params) =>
  apiFetch(`/finance/transparency?${buildTransparencyQuery(params)}`);

export const createFinancialRecord = (payload) =>
  apiFetch('/finance/transparency/records', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const deleteFinancialRecord = (id) =>
  apiFetch(`/finance/transparency/records/${id}`, {
    method: 'DELETE',
  });

export const updateReserveFunds = (payload) =>
  apiFetch('/finance/transparency/reserves', {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const downloadFinancialReport = (format, params) => {
  const ext = format === 'pdf' ? 'pdf' : 'csv';
  return apiDownload(
    `/finance/transparency/export/${ext}?${buildTransparencyQuery(params)}`,
    `barilog-financial-statement.${ext}`
  );
};

// ----------------- Expense & Budget Tracking API (Feature 07 / R7) -----------------
export const getBudgetCategories = (buildingId, includeInactive = false) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  const query = new URLSearchParams({
    buildingId: String(buildingId),
    includeInactive: String(includeInactive),
  });
  return apiFetch(`/expenses/categories?${query.toString()}`);
};

export const createBudgetCategory = (payload) =>
  apiFetch('/expenses/categories', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateBudgetCategory = (id, payload) =>
  apiFetch(`/expenses/categories/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const setBudgetCategoryActive = (id, value) =>
  apiFetch(`/expenses/categories/${id}/active?value=${value}`, {
    method: 'PATCH',
  });

export const deleteBudgetCategory = (id) =>
  apiFetch(`/expenses/categories/${id}`, {
    method: 'DELETE',
  });

export const getBudgetAllocations = ({ buildingId, period, year, month } = {}) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId: String(buildingId) });
  if (period) query.set('period', period);
  if (year) query.set('year', String(year));
  if (period === 'MONTHLY' && month) query.set('month', String(month));
  return apiFetch(`/expenses/allocations?${query.toString()}`);
};

export const createBudgetAllocation = (payload) =>
  apiFetch('/expenses/allocations', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateBudgetAllocation = (id, payload) =>
  apiFetch(`/expenses/allocations/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const getExpenses = ({ buildingId, period, year, month, categoryId } = {}) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId: String(buildingId) });
  if (period) query.set('period', period);
  if (year) query.set('year', String(year));
  if (period === 'MONTHLY' && month) query.set('month', String(month));
  if (categoryId) query.set('categoryId', String(categoryId));
  return apiFetch(`/expenses?${query.toString()}`);
};

export const createExpense = (payload) =>
  apiFetch('/expenses', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateExpense = (id, payload) =>
  apiFetch(`/expenses/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const getBudgetOverview = ({ buildingId, period = 'MONTHLY', year, month } = {}) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve(null);
  const query = new URLSearchParams({ buildingId: String(buildingId), period });
  if (year) query.set('year', String(year));
  if (period === 'MONTHLY' && month) query.set('month', String(month));
  return apiFetch(`/expenses/overview?${query.toString()}`);
};

// ----------------- Document Repository API (Feature 03) -----------------
export const getDocumentCategories = () => apiFetch('/document-categories');

export const getDocuments = (buildingId, { categoryId, search, includeArchived } = {}) => {
  if (!buildingId) return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId: String(buildingId) });
  if (categoryId) query.append('categoryId', categoryId);
  if (search) query.append('search', search);
  if (includeArchived) query.append('includeArchived', 'true');
  return apiFetch(`/documents?${query.toString()}`);
};

// formData: buildingId, title, description, categoryId, accessLevel, expiryDate, file
export const uploadDocument = (formData) =>
  apiFetch('/documents', {
    method: 'POST',
    body: formData,
  });

export const updateDocument = (id, payload) =>
  apiFetch(`/documents/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const archiveDocument = (id) => apiFetch(`/documents/${id}/archive`, { method: 'PATCH' });

export const restoreDocument = (id) => apiFetch(`/documents/${id}/restore`, { method: 'PATCH' });

export const getExpiringDocuments = (buildingId, days = 30) =>
  buildingId ? apiFetch(`/documents/expiring?buildingId=${buildingId}&days=${days}`) : Promise.resolve([]);

// Returns { blob, filename }; inline=true asks the server to allow in-browser preview
export const fetchDocumentFile = (id, inline = false, fallbackFilename = 'document') =>
  apiDownload(`/documents/${id}/file?inline=${inline}`, fallbackFilename);

// ----------------- Community Marketplace API (F21) -----------------
export const getClassLevels = () => apiFetch('/marketplace/class-levels');

export const getMarketplaceListings = (buildingId, { category, search, mine } = {}) => {
  if (!buildingId) return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId: String(buildingId) });
  if (category) query.append('category', category);
  if (search) query.append('search', search);
  if (mine) query.append('mine', 'true');
  return apiFetch(`/marketplace/listings?${query.toString()}`);
};

export const createMarketplaceListing = (payload) =>
  apiFetch('/marketplace/listings', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

// Tutoring: apply / read applications
export const applyAsTutor = (id, university, message) =>
  apiFetch(`/marketplace/listings/${id}/applications`, {
    method: 'POST',
    body: JSON.stringify({ university, message }),
  });

export const getTutorApplications = (id) => apiFetch(`/marketplace/listings/${id}/applications`);

// Furniture: book / cancel booking
export const bookFurniture = (id) => apiFetch(`/marketplace/listings/${id}/book`, { method: 'PATCH' });

export const cancelFurnitureBooking = (id) =>
  apiFetch(`/marketplace/listings/${id}/cancel-booking`, { method: 'PATCH' });

// Owner: close (tutor found / item sold)
export const closeMarketplaceListing = (id) =>
  apiFetch(`/marketplace/listings/${id}/close`, { method: 'PATCH' });

// Manager: moderation
export const hideMarketplaceListing = (id, note) =>
  apiFetch(`/marketplace/listings/${id}/hide`, {
    method: 'PATCH',
    body: JSON.stringify({ note }),
  });

export const restoreMarketplaceListing = (id) =>
  apiFetch(`/marketplace/listings/${id}/restore`, { method: 'PATCH' });

export const selectTutor = (listingId, applicationId) =>
  apiFetch(`/marketplace/listings/${listingId}/applications/${applicationId}/select`, { method: 'PATCH' });

// Events on my marketplace items (for the notification count)
export const getMarketplaceActivity = () => apiFetch('/marketplace/my-activity');

// ----------------- CommuteMate API (resident carpooling) -----------------
// Upcoming rides of a building (today's not yet departed, and tomorrow's)
export const getCommuteRides = (buildingId) => apiFetch(`/commutemate/rides?buildingId=${buildingId}`);

// Post a ride for tomorrow
export const postCommuteRide = (payload) =>
  apiFetch('/commutemate/rides', { method: 'POST', body: JSON.stringify(payload) });

export const startCommuteRide = (id) => apiFetch(`/commutemate/rides/${id}/start`, { method: 'PATCH' });

// Ride reached the destination: waits for a manager to confirm (Done)
export const endCommuteRide = (id) => apiFetch(`/commutemate/rides/${id}/end`, { method: 'PATCH' });

// Manager confirms the trip; the ride and its notifications are removed
export const completeCommuteRide = (id) => apiFetch(`/commutemate/rides/${id}/complete`, { method: 'PATCH' });

export const cancelCommuteRide = (id) => apiFetch(`/commutemate/rides/${id}/cancel`, { method: 'PATCH' });

export const bookCommuteSeat = (id, phone) =>
  apiFetch(`/commutemate/rides/${id}/book`, { method: 'POST', body: JSON.stringify({ phone }) });

export const cancelCommuteBooking = (id) => apiFetch(`/commutemate/rides/${id}/cancel-booking`, { method: 'PATCH' });

export const hideCommuteRide = (id, note) =>
  apiFetch(`/commutemate/rides/${id}/hide`, { method: 'PATCH', body: JSON.stringify({ note }) });

export const restoreCommuteRide = (id) => apiFetch(`/commutemate/rides/${id}/restore`, { method: 'PATCH' });

// Events for the CommuteMate notification count
export const getCommuteActivity = () => apiFetch('/commutemate/my-activity');

// ----------------- Preventive Maintenance Scheduler API (Feature 11 / R11) -----------------
export const getPreventiveSchedules = (buildingId) => {
  const qs = buildingId && buildingId !== 'null' ? `?buildingId=${buildingId}` : '';
  return apiFetch(`/preventive-maintenance/schedules${qs}`);
};

export const createPreventiveSchedule = (payload) =>
  apiFetch('/preventive-maintenance/schedules', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updatePreventiveSchedule = (id, payload) =>
  apiFetch(`/preventive-maintenance/schedules/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const setPreventiveScheduleActive = (id, value) =>
  apiFetch(`/preventive-maintenance/schedules/${id}/active?value=${value}`, {
    method: 'PATCH',
  });

export const generateDueWorkOrders = ({ buildingId, asOfDate } = {}) => {
  const query = new URLSearchParams();
  if (buildingId && buildingId !== 'null') query.set('buildingId', String(buildingId));
  if (asOfDate) query.set('asOfDate', asOfDate);
  const qs = query.toString();
  return apiFetch(`/preventive-maintenance/generate-due${qs ? `?${qs}` : ''}`, {
    method: 'POST',
  });
};

export const getPreventiveWorkOrders = ({ buildingId, status } = {}) => {
  const query = new URLSearchParams();
  if (buildingId && buildingId !== 'null') query.set('buildingId', String(buildingId));
  if (status) query.set('status', status);
  const qs = query.toString();
  return apiFetch(`/preventive-maintenance/work-orders${qs ? `?${qs}` : ''}`);
};

export const getPreventiveWorkOrder = (id) =>
  apiFetch(`/preventive-maintenance/work-orders/${id}`);

export const assignWorkOrderStaff = (id, assignedStaffId) =>
  apiFetch(`/preventive-maintenance/work-orders/${id}/assign`, {
    method: 'PATCH',
    body: JSON.stringify({ assignedStaffId }),
  });

export const updateWorkOrderChecklist = (id, payload) =>
  apiFetch(`/preventive-maintenance/work-orders/${id}/checklist`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const completePreventiveWorkOrder = (id, payload) =>
  apiFetch(`/preventive-maintenance/work-orders/${id}/complete`, {
    method: 'POST',
    body: JSON.stringify(payload || {}),
  });

export const getMaintenanceCalendar = ({ year, month, buildingId } = {}) => {
  const query = new URLSearchParams();
  if (year) query.set('year', String(year));
  if (month) query.set('month', String(month));
  if (buildingId && buildingId !== 'null') query.set('buildingId', String(buildingId));
  const qs = query.toString();
  return apiFetch(`/preventive-maintenance/calendar${qs ? `?${qs}` : ''}`);
};

// ----------------- Repair Vendor & Quotation Management API (Feature 12 / R12) -----------------
export const getVendors = (buildingId, { approvedOnly, specialty, search } = {}) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId: String(buildingId) });
  if (approvedOnly) query.set('approvedOnly', 'true');
  if (specialty) query.set('specialty', specialty);
  if (search) query.set('search', search);
  return apiFetch(`/vendors?${query.toString()}`);
};

export const getVendor = (id) => apiFetch(`/vendors/${id}`);

export const createVendor = (payload) =>
  apiFetch('/vendors', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateVendor = (id, payload) =>
  apiFetch(`/vendors/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const getRepairJobs = (buildingId) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  return apiFetch(`/vendors/jobs?buildingId=${buildingId}`);
};

export const createRepairJob = (payload) =>
  apiFetch('/vendors/jobs', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const getVendorQuotations = (buildingId, { repairJobId, vendorId } = {}) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId: String(buildingId) });
  if (repairJobId) query.set('repairJobId', String(repairJobId));
  if (vendorId) query.set('vendorId', String(vendorId));
  return apiFetch(`/vendors/quotations?${query.toString()}`);
};

export const compareJobQuotations = (jobId) =>
  apiFetch(`/vendors/jobs/${jobId}/compare`);

export const createQuotation = (payload) =>
  apiFetch('/vendors/quotations', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const uploadQuotationDocument = (id, file) => {
  const formData = new FormData();
  formData.append('file', file);
  return apiFetch(`/vendors/quotations/${id}/document`, {
    method: 'POST',
    body: formData,
  });
};

export const awardQuotation = (id, payload) =>
  apiFetch(`/vendors/quotations/${id}/award`, {
    method: 'POST',
    body: JSON.stringify(payload || {}),
  });

export const getVendorInvoices = (buildingId, vendorId) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId: String(buildingId) });
  if (vendorId) query.set('vendorId', String(vendorId));
  return apiFetch(`/vendors/invoices?${query.toString()}`);
};

export const createVendorInvoice = (payload) =>
  apiFetch('/vendors/invoices', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateVendorInvoice = (id, payload) =>
  apiFetch(`/vendors/invoices/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const uploadInvoiceDocument = (id, file) => {
  const formData = new FormData();
  formData.append('file', file);
  return apiFetch(`/vendors/invoices/${id}/invoice-document`, {
    method: 'POST',
    body: formData,
  });
};

export const uploadInvoiceReceipt = (id, file) => {
  const formData = new FormData();
  formData.append('file', file);
  return apiFetch(`/vendors/invoices/${id}/receipt-document`, {
    method: 'POST',
    body: formData,
  });
};

export const getWarrantyRecords = (buildingId, vendorId) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  const query = new URLSearchParams({ buildingId: String(buildingId) });
  if (vendorId) query.set('vendorId', String(vendorId));
  return apiFetch(`/vendors/warranties?${query.toString()}`);
};

export const createWarrantyRecord = (payload) =>
  apiFetch('/vendors/warranties', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateWarrantyRecord = (id, payload) =>
  apiFetch(`/vendors/warranties/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const uploadWarrantyDocument = (id, file) => {
  const formData = new FormData();
  formData.append('file', file);
  return apiFetch(`/vendors/warranties/${id}/document`, {
    method: 'POST',
    body: formData,
  });
};

export const fetchVendorAttachment = (attachmentId, inline = false, fallbackFilename = 'document') =>
  apiDownload(`/vendors/attachments/${attachmentId}/file?inline=${inline}`, fallbackFilename);

// ----------------- Shared Facility Booking API (Feature 13) -----------------
export const getFacilities = (buildingId) => {
  if (!buildingId || buildingId === 'null') return Promise.resolve([]);
  return apiFetch(`/facilities?buildingId=${encodeURIComponent(buildingId)}`);
};

export const createFacility = (payload) =>
  apiFetch('/facilities', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const updateFacility = (id, payload) =>
  apiFetch(`/facilities/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const setFacilityActive = (id, active) =>
  apiFetch(`/facilities/${id}/active?active=${active}`, { method: 'PATCH' });

export const getFacilityAvailability = (id, from, to) => {
  const query = new URLSearchParams();
  if (from) query.set('from', from);
  if (to) query.set('to', to);
  return apiFetch(`/facilities/${id}/availability?${query.toString()}`);
};

export const getFacilityBookings = (facilityId) => {
  const query = facilityId ? `?facilityId=${encodeURIComponent(facilityId)}` : '';
  return apiFetch(`/facilities/bookings${query}`);
};

export const createFacilityBooking = (payload) =>
  apiFetch('/facilities/bookings', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

export const decideFacilityBooking = (id, payload) =>
  apiFetch(`/facilities/bookings/${id}/decision`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });

export const cancelFacilityBooking = (id) =>
  apiFetch(`/facilities/bookings/${id}/cancel`, { method: 'PATCH' });

// ----------------- Smart Notifications & Reminders API (Feature 18) -----------------
export const getNotifications = ({ unreadOnly = false, category } = {}) => {
  const params = new URLSearchParams();
  if (unreadOnly) params.set('unreadOnly', 'true');
  if (category) params.set('category', category);
  const qs = params.toString();
  return apiFetch(`/notifications${qs ? `?${qs}` : ''}`);
};

export const getUnreadNotificationCount = () => apiFetch('/notifications/unread-count');

export const markNotificationRead = (id) =>
  apiFetch(`/notifications/${id}/read`, { method: 'PATCH' });

export const markAllNotificationsRead = () =>
  apiFetch('/notifications/read-all', { method: 'PATCH' });

export const deleteNotification = (id) =>
  apiFetch(`/notifications/${id}`, { method: 'DELETE' });

export const getNotificationPreferences = () => apiFetch('/notifications/preferences');

export const updateNotificationPreferences = (payload) =>
  apiFetch('/notifications/preferences', {
    method: 'PUT',
    body: JSON.stringify(payload),
  });

export const checkSmartReminders = () =>
  apiFetch('/notifications/check-reminders', { method: 'POST' });

// ---- Feature 16: Notices ----
export const getNotices = (params = {}) => {
  const qs = new URLSearchParams(
    Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '')
  ).toString();
  return apiFetch(`/notices${qs ? `?${qs}` : ''}`);
};
export const getNotice = (id) => apiFetch(`/notices/${id}`);
export const createNotice = (payload) =>
  apiFetch('/notices', { method: 'POST', body: JSON.stringify(payload) });
export const updateNotice = (id, payload) =>
  apiFetch(`/notices/${id}`, { method: 'PUT', body: JSON.stringify(payload) });
export const archiveNotice = (id) =>
  apiFetch(`/notices/${id}/archive`, { method: 'PATCH' });
export const restoreNotice = (id) =>
  apiFetch(`/notices/${id}/restore`, { method: 'PATCH' });
export const markNoticeRead = (id) =>
  apiFetch(`/notices/${id}/read`, { method: 'PATCH' });

// ---- Feature 16: Polls ----
export const getPolls = (params = {}) => {
  const qs = new URLSearchParams(
    Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '')
  ).toString();
  return apiFetch(`/polls${qs ? `?${qs}` : ''}`);
};
export const getPoll = (id) => apiFetch(`/polls/${id}`);
export const createPoll = (payload) =>
  apiFetch('/polls', { method: 'POST', body: JSON.stringify(payload) });
export const votePoll = (id, optionId) =>
  apiFetch(`/polls/${id}/vote`, { method: 'POST', body: JSON.stringify({ optionId }) });

// ---- Feature 16: AGM Minutes and Resolutions ----
export const getDecisions = (params = {}) => {
  const qs = new URLSearchParams(
    Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '')
  ).toString();
  return apiFetch(`/decisions${qs ? `?${qs}` : ''}`);
};
export const getDecision = (id) => apiFetch(`/decisions/${id}`);
export const createDecision = (payload) =>
  apiFetch('/decisions', { method: 'POST', body: JSON.stringify(payload) });
export const updateDecision = (id, payload) =>
  apiFetch(`/decisions/${id}`, { method: 'PUT', body: JSON.stringify(payload) });
export const markDecisionRead = (id) =>
  apiFetch(`/decisions/${id}/read`, { method: 'PATCH' });
