import React, { useState, useEffect } from 'react'
import axios from 'axios'

interface Project {
  id: string
  name: string
  technology: string
  status: string
  created_at: string
}

interface UsageSummary {
  total_cost: number
  total_tokens: number
  daily_usage: Array<{ date: string; tokens: number; cost: number }>
}

interface SystemHealth {
  status: string
  components: Record<string, boolean>
}

const HomeDashboard: React.FC = () => {
  const [projects, setProjects] = useState<Project[]>([])
  const [usage, setUsage] = useState<UsageSummary>({ total_cost: 0, total_tokens: 0, daily_usage: [] })
  const [health, setHealth] = useState<SystemHealth>({ status: 'healthy', components: {} })
  const [loading, setLoading] = useState(true)

  // Fetch data from backend APIs
  useEffect(() => {
    const loadData = async () => {
      try {
        // Fetch projects
        const projectsResp = await axios.get('/api/projects', {
          baseURL: 'http://127.0.0.1:8000',
          withCredentials: true
        })
        setProjects(projectsResp.data.projects || [])

        // Fetch usage summary
        const usageResp = await axios.get('/api/usage', {
          baseURL: 'http://127.0.0.1:8000',
          params: { days: 30 },
          withCredentials: true
        })
        setUsage(usageResp.data)

        // Fetch system health
        const healthResp = await axios.get('/api/system-health', {
          baseURL: 'http://127.0.0.1:8000',
          withCredentials: true
        })
        setHealth(healthResp.data)
      } catch (error) {
        console.error('Failed to load dashboard data:', error)
      } finally {
        setLoading(false)
      }
    }

    loadData()
  }, [])

  if (loading) {
    return <div className="loading">Loading dashboard...</div>
  }

  return (
    <div className="home-dashboard">
      <h2>Dashboard</h2>
      
      {/* Projects Section */}
      <div className="section">
        <h3>My Projects</h3>
        {projects.length === 0 ? (
          <p>No projects found. Create your first project!</p>
        ) : (
          <ul>
            {projects.map(project => (
              <li key={project.id} className="project-item">
                <div className="project-info">
                  <strong>{project.name}</strong>
                  <span>{project.technology}</span>
                </div>
                <span>{project.status}</span>
              </li>
            ))}
          </ul>
        )}
      </div>

      {/* Usage Summary Section */}
      <div className="section">
        <h3>Usage Summary (30 days)</h3>
        <div className="usage-grid">
          <div className="usage-card">
            <div className="usage-value">${usage.total_cost.toFixed(2)}</div>
            <div>Total Cost</div>
          </div>
          <div className="usage-card">
            <div className="usage-value">{usage.total_tokens}</div>
            <div>Total Tokens</div>
          </div>
          <div className="usage-card">
            <div className="usage-value">{usage.daily_usage.length} days</div>
            <div>Active Days</div>
          </div>
        </div>
      </div>

      {/* System Health Section */}
      <div className="section">
        <h3>System Health</h3>
        <div className="health-indicators">
          <div className={`health-indicator ${health.status === 'healthy' ? 'healthy' : 'unhealthy'}`}>
            <span>{health.status}</span>
          </div>
        </div>
      </div>
    </div>
  )
}

export default HomeDashboard
