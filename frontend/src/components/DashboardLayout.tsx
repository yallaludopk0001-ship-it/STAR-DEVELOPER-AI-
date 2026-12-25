import React from 'react'
import { Container } from 'antd'
import './DashboardLayout.css'

interface DashboardLayoutProps {
  children: React.ReactNode
  currentView: string
  setView: (view: string) => void
  logout: () => void
}

const DashboardLayout: React.FC<DashboardLayoutProps> = ({ children, currentView, setView, logout }) => {
  return (
    <div className="dashboard-container">
      <header className="dashboard-header">
        <div className="header-content">
          <h1>STAR DEVELOPER AI</h1>
          <div className="header-actions">
            <button onClick={logout} className="btn-logout">
              <Logout className="icon" /> Logout
            </button>
          </div>
        </div>
      </header>
      <main className="dashboard-main">
        <Container>{children}</Container>
      </main>
    </div>
  )
}

export default DashboardLayout
