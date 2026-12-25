import React, { useState, useEffect } from 'react'
import axios from 'axios'

interface ProjectFile {
  id: string
  name: string
  path: string
  type: 'file' | 'folder'
  size: number
  last_modified: string
}

const FileExplorer: React.FC = () => {
  const [files, setFiles] = useState<ProjectFile[]>([])
  const [currentPath, setCurrentPath] = useState<string>('/')
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const loadFiles = async () => {
      try {
        const response = await axios.get('/api/projects', {
          baseURL: 'http://127.0.0.1:8000',
          withCredentials: true
        })
        const projects = response.data.projects || []
        
        // Get files from the first project
        if (projects.length > 0) {
          const projectPath = projects[0].path || ''
          const filesResp = await axios.get(`/api/projects/${projects[0].id}/files`, {
            baseURL: 'http://127.0.0.1:8000',
            withCredentials: true
          })
          setFiles(filesResp.data.files || [])
          setCurrentPath(projectPath)
        }
        setLoading(false)
      } catch (error) {
        console.error('Failed to load files:', error)
        setLoading(false)
      }
    }

    loadFiles()
  }, [])

  const navigateUp = () => {
    const parts = currentPath.split('/').filter(Boolean)
    if (parts.length > 1) {
      setCurrentPath(parts.slice(0, -1).join('/') || '/')
    }
  }

  const navigateTo = (path: string) => {
    setCurrentPath(path)
  }

  if (loading) {
    return <div className="loading">Loading files...</div>
  }

  return (
    <div className="file-explorer">
      <h2>File Explorer</h2>
      
      {/* Breadcrumbs */}
      <div className="breadcrumbs">
        <span>ROOT</span>
        {currentPath.split('/').filter(Boolean).map((part, i) => (
          <span key={i}>
            {'>' + part}
          </span>
        ))}
        <button onClick={navigateUp} style={{ marginLeft: '10px', cursor: 'pointer' }}>&uparrow;</button>
      </div>
      
      {/* File List */}
      <div className="file-list">
        {files.map((file) => (
          <div key={file.id} className="file-item" style={{ display: 'flex', alignItems: 'center', marginBottom: '8px' }}>
            <span className={file.type === 'folder' ? 'folder-icon' : 'file-icon'} />
            <span className="file-name" style={{ marginLeft: '8px' }}>{file.name}</span>
            {file.type === 'file' && (
              <span className="file-size" style={{ marginLeft: 'auto', fontSize: '0.875rem', color: '#64748b' }}>
                {file.size > 0 ? `${file.size} bytes` : ''}
              </span>
            )}
          </div>
        ))}
      </div>
      
      {/* Empty state */}
      {files.length === 0 && <p style={{ textAlign: 'center', color: '#64748b' }}>No files found. Create a project to add files.</p>}
    </div>
  )
}

export default FileExplorer
