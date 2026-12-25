import React, { useState, useEffect } from 'react'
import '@fontsource/open-sans'
import '@fontsource/roboto'
import './index.css'
import Sidebar from './components/Sidebar'
import DashboardLayout from './components/DashboardLayout'
import HomeDashboard from './pages/HomeDashboard'
import AIChat from './pages/AIChat'
import CodingAssistant from './pages/CodingAssistant'
import ProviderManager from './pages/ProviderManager'
import FileExplorer from './pages/FileExplorer'
import UsageAnalytics from './pages/UsageAnalytics'
import AdminSettings from './pages/AdminSettings'

const App: React.FC = () => {
  const [view, setView] = useState<'home' | 'dashboard'>('dashboard')
  const [userAuthenticated, setUserAuthenticated] = useState<boolean>(false)
  const [currentPage, setCurrentPage] = useState<'home' | 'ai-chat' | 'coding' | 'projects' | 'files' | 'providers' | 'models' | 'build' | 'analytics' | 'admin'>('home')

  // Check authentication status
  useEffect(() => {
    const token = localStorage.getItem('authToken')
    if (token) {
      setUserAuthenticated(true)
    }
  }, [])

  const login = () => {
    const token = 'mock-jwt-token'
    localStorage.setItem('authToken', token)
    setUserAuthenticated(true)
    setView('dashboard')
    setCurrentPage('home')
  }

  const logout = () => {
    localStorage.removeItem('authToken')
    setUserAuthenticated(false)
    setView('home')
    setCurrentPage('home')
  }

  // Page navigation
  const navigate = (page: string) => {
    setCurrentPage(page)
  }

  // Page rendering based on current view and page
  let pageContent: React.ReactNode

  if (!userAuthenticated) {
    pageContent = (
      <div className="home-screen">
        <h1>STAR DEVELOPER AI</h1>
        <p>AI-Powered Software Development Platform</p>
        <div className="home-features">
          <div className="feature-card">
            <h3>🤖 AI Projects</h3>
            <p>Generate software from natural language</p>
          </div>
          <div className="feature-card">
            <h3>📱 Android Apps</h3>
            <p>Build and generate APK/AAB files</p>
          </div>
          <div className="feature-card">
            <h3>🌐 Web Apps</h3>
            <p>Create responsive websites</p>
          </div>
        </div>
        <button onClick={() => setView('dashboard')} className="btn-primary">
          Get Started
        </button>
      </div>
    )
  } else {
    // Dashboard view with sidebar and page content
    const pageMap: Record<string, React.ReactNode> = {
      home: <HomeDashboard />,
      ai-chat: <AIChat />,
      coding: <CodingAssistant />,
      projects: <div><h3>Projects Management</h3><p>Project management features coming soon</p></div>,
      files: <FileExplorer />,
      providers: <ProviderManager />,
      models: <div><h3>AI Model Manager</h3><p>Model management features coming soon</p></div>,
      build: <div><h3>Build Console</h3><p>Build console features coming soon</p></div>,
      analytics: <UsageAnalytics />,
      admin: <AdminSettings />,
    }

    pageContent = (
      <DashboardLayout
        currentView={view}
        setView={setView}
        logout={logout}
      >
        <Sidebar />
        <div className="main-content">
          {pageMap[currentPage]}
        </div>
      </DashboardLayout>
    )
  }

  return (
    <div className="app">
      {userAuthenticated ? null : (
        <div className="auth-screen">
          <div className="auth-card">
            <h2>STAR DEVELOPER AI</h2>
            <p>AI-Powered Software Development Platform</p>
            <button onClick={login} className="btn-primary">Sign In</button>
          </div>
        </div>
      )}
      {userAuthenticated ? (
        <div>{pageContent}</div>
      )}
    </div>
  )
}

export default App
