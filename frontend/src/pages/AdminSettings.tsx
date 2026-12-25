import React, { useState } from 'react'

interface AdminSetting {
  key: string
  value: string
  description: string
}

const AdminSettings: React.FC = () => {
  const [settings, setSettings] = useState<AdminSetting[]>([
    { key: 'api_provider', value: 'openai', description: 'Default AI provider' },
    { key: 'model_name', value: 'gpt-3.5-turbo', description: 'Default model name' },
    { key: 'rate_limit', value: '100', description: 'Requests per minute' },
    { key: 'theme', value: 'dark', description: 'UI theme (dark/light)' },
    { key: 'auto_failover', value: 'true', description: 'Auto-failover enabled' },
  ])

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault()
    const formData = new FormData(e.target as HTMLFormElement)
    const settingsData: Record<string, string> = {}
    formData.forEach((value, key) => {
      settingsData[key] = value as string
    })
    console.log('Saving settings:', settingsData)
    // In a real app, would send to backend API
    alert('Settings saved successfully!')
  }

  return (
    <div className="admin-settings">
      <h2>Admin Settings</h2>
      <p>Configure global settings for the STAR DEVELOPER AI platform</p>
      
      <form onSubmit={handleSave} style={{ maxWidth: '600px', margin: '0 auto' }}>
        {settings.map((setting) => (
          <div key={setting.key} style={{ marginBottom: '16px', paddingBottom: '16px', borderBottom: '1px solid #e2e8f0' }}>
            <label style={{ display: 'block', marginBottom: '4px' }}>{setting.description}</label>
            <div style={{ display: 'flex', gap: '10px' }}>
              <input
                type="text"
                value={setting.value}
                onChange={(e) => {
                  // Update state locally
                  const newSettings = settings.map(s =>
                    s.key === setting.key ? { ...s, value: e.target.value } : s
                  )
                  setSettings(newSettings)
                }}
                style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: 4 }}
              </input>
              <span style={{ color: '#64748b', fontSize: '0.875rem' }}>{setting.description}</span>
            </div>
          </div>
        ))}
        
        <div style={{ marginTop: '24px', display: 'flex', justifyContent: 'flex-end' }}>
          <button type="submit" style={{ background: '#10b981', color: 'white', border: 'none', padding: '8px 16px', borderRadius: 6, cursor: 'pointer' }}>
            Save Changes
          </button>
        </div>
      </form>
    </div>
  )
}

export default AdminSettings
