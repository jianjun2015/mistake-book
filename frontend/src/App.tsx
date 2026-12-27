import React, { Suspense, lazy } from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { Spin } from 'antd';

// 路由级懒加载：首屏只加载登录页/概览页，其余页面按需加载（显著减少首屏 JS 体积）
const LoginPage = lazy(() => import('./pages/LoginPage'));
const RegisterPage = lazy(() => import('./pages/RegisterPage'));
const DashboardPage = lazy(() => import('./pages/DashboardPage'));
const MistakeList = lazy(() => import('./pages/MistakeList'));
const MistakeFormPage = lazy(() => import('./pages/MistakeForm'));
const MistakeDetail = lazy(() => import('./pages/MistakeDetail'));
const SearchPage = lazy(() => import('./pages/SearchPage'));
const ReviewTodayPage = lazy(() => import('./pages/ReviewToday'));
const StudyRecordsPage = lazy(() => import('./pages/StudyRecords'));
const KnowledgeSummaryPage = lazy(() => import('./pages/knowledge-summary'));
const PhoneticLearningPage = lazy(() => import('./pages/phonetic-learning'));
const PhoneticPracticePage = lazy(() => import('./pages/phonetic-practice'));
const MathSpecialPage = lazy(() => import('./pages/math-special'));
const AITechPage = lazy(() => import('./pages/ai-tech'));
const KnowledgeBasePage = lazy(() => import('./pages/knowledge-base'));
const CustomerServicePage = lazy(() => import('./pages/customer-service'));
const AgentWorkbench = lazy(() => import('./pages/agent-workbench'));
const LearningMethodsPage = lazy(() => import('./pages/learning-methods'));
const ExtendedPracticePage = lazy(() => import('./pages/extended-practice'));
const PerformancePage = lazy(() => import('./pages/performance'));

const PageLoading: React.FC = () => (
  <div style={{ minHeight: '60vh', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
    <Spin size="large" tip="加载中..." />
  </div>
);

const ProtectedRoute: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { isAuthenticated, loading } = useAuth();
  if (loading) return <div style={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center' }}><Spin size="large" tip="加载中..." /></div>;
  if (!isAuthenticated) return <Navigate to="/login" replace />;
  return <>{children}</>;
};

const GuestRoute: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { isAuthenticated, loading } = useAuth();
  if (loading) return <div style={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center' }}><Spin size="large" tip="加载中..." /></div>;
  if (isAuthenticated) return <Navigate to="/dashboard" replace />;
  return <>{children}</>;
};

const AppRoutes: React.FC = () => (
  <Suspense fallback={<PageLoading />}>
    <Routes>
      <Route path="/login" element={<GuestRoute><LoginPage /></GuestRoute>} />
      <Route path="/register" element={<GuestRoute><RegisterPage /></GuestRoute>} />
      <Route path="/" element={<ProtectedRoute><Navigate to="/dashboard" replace /></ProtectedRoute>} />
      <Route path="/dashboard" element={<ProtectedRoute><DashboardPage /></ProtectedRoute>} />
      <Route path="/mistakes" element={<ProtectedRoute><MistakeList /></ProtectedRoute>} />
      <Route path="/mistakes/add" element={<ProtectedRoute><MistakeFormPage /></ProtectedRoute>} />
      <Route path="/mistakes/edit/:id" element={<ProtectedRoute><MistakeFormPage /></ProtectedRoute>} />
      <Route path="/mistakes/:id" element={<ProtectedRoute><MistakeDetail /></ProtectedRoute>} />
      <Route path="/search" element={<ProtectedRoute><SearchPage /></ProtectedRoute>} />
      <Route path="/review" element={<ProtectedRoute><ReviewTodayPage /></ProtectedRoute>} />
      <Route path="/study-records" element={<ProtectedRoute><StudyRecordsPage /></ProtectedRoute>} />
      <Route path="/knowledge-summary" element={<ProtectedRoute><KnowledgeSummaryPage /></ProtectedRoute>} />
      <Route path="/phonetic-learning" element={<ProtectedRoute><PhoneticLearningPage /></ProtectedRoute>} />
      <Route path="/phonetic-practice" element={<ProtectedRoute><PhoneticPracticePage /></ProtectedRoute>} />
      <Route path="/math-special" element={<ProtectedRoute><MathSpecialPage /></ProtectedRoute>} />
      <Route path="/ai-tech" element={<ProtectedRoute><AITechPage /></ProtectedRoute>} />
      <Route path="/learning-methods" element={<ProtectedRoute><LearningMethodsPage /></ProtectedRoute>} />
      <Route path="/knowledge-base" element={<ProtectedRoute><KnowledgeBasePage /></ProtectedRoute>} />
      <Route path="/customer-service" element={<ProtectedRoute><CustomerServicePage /></ProtectedRoute>} />
      <Route path="/agent-workbench" element={<ProtectedRoute><AgentWorkbench /></ProtectedRoute>} />
      <Route path="/extended-practice" element={<ProtectedRoute><ExtendedPracticePage /></ProtectedRoute>} />
      <Route path="/performance" element={<ProtectedRoute><PerformancePage /></ProtectedRoute>} />
      <Route path="*" element={<Navigate to="/dashboard" replace />} />
    </Routes>
  </Suspense>
);

const App: React.FC = () => (
  <BrowserRouter>
    <AuthProvider>
      <AppRoutes />
    </AuthProvider>
  </BrowserRouter>
);

export default App;
