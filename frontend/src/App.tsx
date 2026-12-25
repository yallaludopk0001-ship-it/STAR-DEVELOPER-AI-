import React, { useState, useEffect } from 'react'
import { BrowserRouter as Router, Routes, Route, Link, useNavigate } from 'react-router-dom'
import '@fontsource/open-sans'
import '@fontsource/roboto'
import 'antd/dist/antd.css'
import 'lucide-react/css/antd.css'
import axios from 'axios'
import '@fontsource/open-sans'
import '@fontsource/roboto'
import AppBody from './components/DashboardLayout'
import HomeDashboard from './pages/HomeDashboard'
import AIChat from './pages/AIChat'
import CodingAssistant from './pages/CodingAssistant'
import ProjectManager from './pages/ProjectManager'
import FileExplorer from './pages/FileExplorer'
import ProviderManager from './pages/ProviderManager'
import ModelManager from './pages/ModelManager'
import UsageAnalytics from './pages/UsageAnalytics'
import Authentication from './pages/Authentication'
import AdminSettings from './pages/AdminSettings'

const App: React.FC = () => {
  const [userAuthenticated, setUserAuthenticated] = useState<boolean>(false)
  const navigate = useNavigate()

  // Check authentication status
  useEffect(() => {
    const token = localStorage.getItem('authToken')
    if (token) {
      setUserAuthenticated(true)
      navigate('/home')
    }
  }, [])

  const login = () => {
    const token = 'mock-jwt-token'
    localStorage.setItem('authToken', token)
    setUserAuthenticated(true)
    navigate('/home')
  }

  const logout = () => {
    localStorage.removeItem('authToken')
    setUserAuthenticated(false)
    navigate('/')
  }

  if (!userAuthenticated) {
    return (
      <div className="auth-screen">
        <div className="auth-card">
          <h2>STAR DEVELOPER AI</h2>
          <p>AI-Powered Software Development Platform</p>
          <button onClick={login} className="btn-primary">
            Sign In
          </button>
        </div>
      </div>
    )
  }

  return (
    <Router>
      <div className="app">
        <nav className="navbar">
          <Link to="/home" className="nav-link">Home</Link>
          <Link to="/ai-chat" className="nav-link">AI Chat</Link>
          <Link to="/coding" className="nav-link">Coding Assistant</Link>
          <Link to="/projects" className="nav-link">Projects</Link>
          <Link to="/files" className="nav-link">File Explorer</Link>
          <Link to="/providers" className="nav-link">Providers</Link>
          <Link to="/models" className="nav-link">Models</Link>
          <Link to="/build" className="nav-link">Build Console</Link>
          <Link to="/analytics" className="nav-link">Analytics</Link>
          <Link to="/admin" className="nav-link">Admin</Link>
          <button onClick={logout} className="nav-logout">Logout</button>
        </nav>

        <main className="main-content">
          <Routes>
            <Route path="/home" element={<HomeDashboard />} />
            <Route path="/ai-chat" element={<AIChat />} />
            <Route path="/coding" element={<CodingAssistant />} />
            <Route path="/projects" element={<ProjectManager />} />
            <Route path="/files" element={<FileExplorer />} />
            <Route path="/providers" element={<ProviderManager />} />
            <Route path="/models" element={<ModelManager />} />
            <Route path="/build" element={<div><h3>Build Console</h3><p>Build console features</p></div>} />
            <Route path="/analytics" element={<UsageAnalytics />} />
            <Route path="/admin" element={<AdminSettings />} />
          </Routes>
        </main>
      </div>
    </Router>
  )
}

export default App
