import React, { useContext } from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider, AuthContext } from './context/AuthContext';
import AppLayout from './components/layout/AppLayout';
import Login from './pages/Auth/Login';
import Register from './pages/Auth/Register';
import ApartmentRegistry from './pages/ApartmentRegistry/ApartmentRegistry';
import Overview from './pages/Overview/Overview';
import ResidentDirectory from './pages/ResidentDirectory/ResidentDirectory';
import ServiceCharges from './pages/ServiceCharges/ServiceCharges';
import FinancialTransparency from './pages/FinancialTransparency/FinancialTransparency';
import ExpenseTrackingView from './pages/ExpenseTracking/ExpenseTrackingView';
import ResidentManagementView from './pages/ResidentManagement/ResidentManagementView';
import GuestAshbe from './pages/GuestAshbe/GuestAshbe';
import ParcelRegister from './pages/ParcelRegister/ParcelRegister';
import IncidentReporting from './pages/IncidentReporting/IncidentReporting';
import Maintenance from './pages/Maintenance/Maintenance';
import CommunityMarketplaceView from './pages/CommunityMarketplace/CommunityMarketplaceView';
import CommuteMateView from './pages/CommuteMate/CommuteMateView';
import DocumentRepositoryView from './pages/DocumentRepository/DocumentRepositoryView';
import PreventiveMaintenanceView from './pages/PreventiveMaintenance/PreventiveMaintenanceView';
import VendorDirectoryView from './pages/VendorManagement/VendorDirectoryView';
import SharedFacilitiesView from './pages/SharedFacilities/SharedFacilitiesView';
import Notifications from './pages/Notifications/Notifications';
import CommunityView from './pages/Community/CommunityView';

const ProtectedRoute = ({ children }) => {
  const { user, loading } = useContext(AuthContext);

  if (loading) {
    return (
      <div style={loadingStyles}>
        <div style={{ fontSize: '14px', color: 'var(--text-muted)' }}>
          Verifying session...
        </div>
      </div>
    );
  }

  if (!user) {
    return <Navigate to="/login" replace />;
  }

  return children;
};

export const App = () => {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          {/* Public Auth Routes */}
          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />

          {/* Protected Application Routes */}
          <Route
            path="/"
            element={
              <ProtectedRoute>
                <AppLayout />
              </ProtectedRoute>
            }
          >
            <Route index element={<Overview />} />
            <Route path="apartments" element={<ApartmentRegistry />} />
            <Route path="residents" element={<ResidentManagementView />} />
            <Route path="directory" element={<ResidentDirectory />} />
            <Route path="finance" element={<ServiceCharges />} />
            <Route path="expenses" element={<ExpenseTrackingView />} />
            <Route path="transparency" element={<FinancialTransparency />} />
            <Route path="guests" element={<GuestAshbe />} />
            <Route path="parcels" element={<ParcelRegister />} />
            <Route path="incidents" element={<IncidentReporting />} />
            <Route path="maintenance" element={<Maintenance />} />
            <Route path="marketplace" element={<CommunityMarketplaceView />} />
            <Route path="commutemate" element={<CommuteMateView />} />
            <Route path="documents" element={<DocumentRepositoryView />} />
            <Route path="preventive-maintenance" element={<PreventiveMaintenanceView />} />
            <Route path="vendors" element={<VendorDirectoryView />} />
            <Route path="facilities" element={<SharedFacilitiesView />} />
            <Route path="notifications" element={<Notifications />} />
            <Route path="community" element={<CommunityView />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Route>
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
};

const loadingStyles = {
  height: '100vh',
  display: 'flex',
  alignItems: 'center',
  justifyContent: 'center',
  backgroundColor: 'var(--bg-canvas)',
};

export default App;
