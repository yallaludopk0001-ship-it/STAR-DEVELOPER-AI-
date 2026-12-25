import React from 'react'
import { Menu } from 'antd'
import { Home, MessageSquare, Code, Folder, FileText, Corners, Brain, Zap, Microscope, BarChart, Shield } from 'lucide-react'

const Sidebar: React.FC = () => {
  const navigationItems = [
    { name: 'Home', icon: Home, path: '/home' },
    { name: 'AI Chat', icon: MessageSquare, path: '/ai-chat' },
    { name: 'Coding Assistant', icon: Code, path: '/coding' },
    { name: 'Projects', icon: Folder, path: '/projects' },
    { name: 'File Explorer', icon: FileText, path: '/files' },
    { name: 'AI Providers', icon: Corners, path: '/providers' },
    { name: 'AI Models', icon: Brain, path: '/models' },
    { name: 'Build Console', icon: Zap, path: '/build' },
    { name: 'Testing', icon: Microscope, path: '/testing' },
    { name: 'Usage Analytics', icon: BarChart, path: '/analytics' },
    { name: 'Admin Settings', icon: Shield, path: '/admin' },
  ]

  return (
    <div className="sidebar">
      <div className="sidebar-header">
        <h2>STAR DEVELOPER AI</h2>
      </div>
      <Menu
        mode="vertical"
        items={navigationItems.map(item => ({
          key: item.path,
          label: <span>{item.icon} {item.name}</span>,
          onClick: () => {
            // Handle navigation
            console.log('Navigating to:', item.name)
          }
        }))
      )}
    </div>
  )
}

export default Sidebar
