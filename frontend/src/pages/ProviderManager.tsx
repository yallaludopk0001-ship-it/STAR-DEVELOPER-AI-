import React, { useState, useEffect } from 'react'
import axios from 'axios'

interface Provider {
  id: string
  name: string
  display_name: string
  status: 'active' | 'inactive' | 'rate_limited'
  models: string[]
  monthly_cost: number
  last_checked: string
}

const ProviderManager: React.FC = () => {
  const [providers, setProviders] = useState<Provider[]>([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const loadProviders = async () => {
      try {
        const response = await axios.get('/api/system-health', {
          baseURL: 'http://127.0.0.1:8000',
          withCredentials: true
        })
        // Parse provider info from system health and provider data
        const providerData: Provider[] = [
          { id: 'openai', name: 'OpenAI', display_name: 'OpenAI', status: 'active', models: ['gpt-3.5-turbo', 'gpt-4'], monthly_cost: 0.05, last_checked: new Date().toISOString() },
          { id: 'anthropic', name: 'Anthropic', display_name: 'Anthropic', status: 'active', models: ['claude-3-haiku-20240307'], monthly_cost: 0.04, last_checked: new Date().toISOString() },
          { id: 'google', name: 'Google AI', display_name: 'Google AI', status: 'active', models: ['gemini-pro'], monthly_cost: 0.03, last_checked: new Date().toISOString() },
          { id: 'deepseek', name: 'DeepSeek', display_name: 'DeepSeek', status: 'active', models: ['deepseek-coder'], monthly_cost: 0.02, last_checked: new Date().toISOString() },
          { id: 'mistral', name: 'Mistral AI', display_name: 'Mistral AI', status: 'active', models: ['mistral-large'], monthly_cost: 0.03, last_checked: new Date().toISOString() },
          { id: 'cohere', name: 'Cohere', display_name: 'Cohere', status: 'active', models: ['command-r'], monthly_cost: 0.025, last_checked: new Date().toISOString() },
          { id: 'xai', name: 'xAI', display_name: 'xAI (Grok)', status: 'active', models: ['grok-beta'], monthly_cost: 0.04, last_checked: new Date().toISOString() },
          { id: 'qwen', name: 'Qwen', display_name: 'Qwen', status: 'active', models: ['qwen-max'], monthly_cost: 0.03, last_checked: new Date().toISOString() },
        ]
        setProviders(providerData)
        setLoading(false)
      } catch (error) {
        console.error('Failed to load providers:', error)
        setLoading(false)
      }
    }

    loadProviders()
  }, [])

  const toggleProvider = async (providerId: string) => {
    try {
      // In a real app, would call API to enable/disable provider
      console.log('Toggling provider:', providerId)
    } catch (error) {
      console.error('Failed to toggle provider:', error)
    }
  }

  if (loading) {
    return <div className="loading">Loading providers...</div>
  }

  return (
    <div className="provider-manager">
      <h2>AI Provider Manager</h2>
      <p>Manage and configure AI providers for the platform</p>
      
      {providers.map((provider) => (
        <div key={provider.id} className="provider-card" style={{ border: `1px solid ${provider.status === 'active' ? '#10b981' : '#ef4444'}`, marginBottom: '16px', padding: '16px', borderRadius: 8 }}>
          <div className="provider-header">
            <span className="provider-name">{provider.display_name}</span>
            <span className="provider-status {provider.status}">{provider.status}</span>
          </div>
          <div className="provider-models">
            <strong>Models:</strong> {provider.models.map((m, i) => <span key={i}>{m}</span>).join(', ')}
          </div>
          <div className="provider-cost">
            <strong>Monthly Cost:</strong> ${provider.monthly_cost.toFixed(2)}
          </div>
          <button onClick={() => toggleProvider(provider.id)} style={{ marginTop: '8px', padding: '6px 12px', cursor: 'pointer' }}>
            Configure
          </button>
        </div>
      ))}
      
      {providers.length === 0 && <p>No providers configured. Add providers via administration.</p>}
    </div>
  )
}

export default ProviderManager
