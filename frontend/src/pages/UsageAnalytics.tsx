import React, { useState, useEffect } from 'react'
import axios from 'axios'

interface DailyUsage {
  date: string
  tokens: number
  cost: number
}

interface UsageAnalytics {
  total_cost: number
  total_tokens: number
  daily_usage: DailyUsage[]
  provider_breakdown: Record<string, { tokens: number; cost: number }>
}

const UsageAnalytics: React.FC = () => {
  const [usage, setUsage] = useState<UsageAnalytics>({
    total_cost: 0,
    total_tokens: 0,
    daily_usage: [],
    provider_breakdown: {}
  })
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const loadUsage = async () => {
      try {
        const response = await axios.get('/api/usage', {
          baseURL: 'http://127.0.0.1:8000',
          params: { days: 30 },
          withCredentials: true
        })
        setUsage(response.data)
        setLoading(false)
      } catch (error) {
        console.error('Failed to load usage analytics:', error)
        setLoading(false)
      }
    }

    loadUsage()
  }, [])

  if (loading) {
    return <div className="loading">Loading analytics...</div>
  }

  return (
    <div className="usage-analytics">
      <h2>Usage & Cost Analytics</h2>
      
      {/* Summary Cards */}
      <div className="summary-cards">
        <div className="summary-card">
          <div className="summary-value">${usage.total_cost.toFixed(2)}</div>
          <div>Total Cost</div>
        </div>
        <div className="summary-card">
          <div className="summary-value">{usage.total_tokens}</div>
          <div>Total Tokens</div>
        </div>
        <div className="summary-card">
          <div className="summary-value">{usage.daily_usage.length} days</div>
          <div>Active Period</div>
        </div>
      </div>
      
      {/* Daily Usage Chart */}
      <div className="daily-usage">
        <h3>Daily Token Usage</h3>
        <div className="usage-chart">
          {usage.daily_usage.map((day) => (
            <div key={day.date} className="usage-bar">
              <div className="usage-bar-fill" style={{ width: `${day.tokens / 1000}px`, height: '20px', background: '#3b82f6' }}></div>
              <span className="usage-bar-label">{day.date}: {day.tokens} tokens</span>
            </div>
          ))}
        </div>
      </div>
      
      {/* Provider Breakdown */}
      <div className="provider-breakdown">
        <h3>Provider Breakdown</h3>
        <div className="provider-tags">
          {Object.entries(usage.provider_breakdown).map(([provider, data], index) => (
            <span key={provider} className="provider-tag">
              {provider}: ${data.cost.toFixed(2)} ({data.tokens} tokens)
            </span>
          ))}
        </div>
      </div>
    </div>
  )
}

export default UsageAnalytics
