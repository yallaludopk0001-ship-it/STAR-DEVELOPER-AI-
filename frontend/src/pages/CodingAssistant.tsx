import React, { useState, useEffect } from 'react'
import axios from 'axios'

interface CodeGeneration {
  id: string
  prompt: string
  language: string
  code: string
  generated_at: string
}

const CodingAssistant: React.FC = () => {
  const [generations, setGenerations] = useState<CodeGeneration[]>([])
  const [currentPrompt, setCurrentPrompt] = useState('')
  const [selectedLanguage, setSelectedLanguage] = useState<'python' | 'javascript' | 'typescript' | 'java' | 'html' | 'css'>('python')
  const [isGenerating, setIsGenerating] = useState(false)

  // Fetch generation history
  useEffect(() => {
    const loadGenerations = async () => {
      try {
        // In a real app, would fetch from backend
        // For now, generate some sample data
        const sampleGenerations: CodeGeneration[] = [
          {
            id: '1',
            prompt: 'Create a todo list app',
            language: 'python',
            code: '# Todo list app\nimport tkinter as tk\n\ndef main():\n    root = tk.Tk()\n    root.title(\"Todo List\")\n    root.geometry(\"400x400\")\n    \n    tasks = []\n    \n    def add_task():\n        task = task_entry.get()\n        if task:\n            tasks.append(task)\n            task_entry.delete(0, tk.END)\n            update_task_list()\n    \n    def update_task_list():\n        for task in tasks:\n            label = tk.Label(root, text=task)\n            label.pack()\n    \n    label = tk.Label(root, text=\"Enter a task:\")\n    label.pack()\n    task_entry = tk.Entry(root)\n    task_entry.pack()\n    btn = tk.Button(root, text=\"Add Task\", command=add_task)\n    btn.pack()\n    root.mainloop()\n',
            generated_at: new Date(Date.now() - 86400000).toISOString()
          },
          {
            id: '2',
            prompt: 'Create a responsive website header',
            language: 'html',
            code: '<header>\n  <nav>\n    <ul>\n      <li><a href=\"/\">Home</a></li>\n      <li><a href=\"/about\">About</a></li>\n    </ul>\n  </nav>\n</header>',
            generated_at: new Date(Date.now() - 172800000).toISOString()
          }
        ]
        setGenerations(sampleGenerations)
      } catch (error) {
        console.error('Failed to load generations:', error)
      }
    }

    loadGenerations()
  }, [])

  // Generate code
  const generateCode = async () => {
    if (!currentPrompt.trim()) return

    setIsGenerating(true)
    setGenerations(prev => [
      ...prev,
      {
        id: Date.now().toString(),
        prompt: currentPrompt,
        language: selectedLanguage,
        code: '// Generating code...',
        generated_at: new Date().toISOString()
      }
    ])

    try {
      const response = await axios.post(
        '/api/generate-code',
        {
          description: currentPrompt,
          language: selectedLanguage,
        },
        {
          baseURL: 'http://127.0.0.1:8000',
          withCredentials: true
        }
      )

      // Update the last generation with actual code
      setGenerations(prev => {
        const last = prev.length - 1
        return [
          ...prev.slice(0, last),
          { ...prev[last], code: response.data.code || 'No code generated', generated_at: new Date().toISOString() }
        ]
      })
    } catch (error) {
      // Update the last generation with error
      setGenerations(prev => {
        const last = prev.length - 1
        return [
          ...prev.slice(0, last),
          { ...prev[last], code: 'Error: ' + (error.response?.data || error.message), generated_at: new Date().toISOString() }
        ]
      })
    } finally {
      setIsGenerating(false)
    }
  }

  if (generations.length === 0 && !isGenerating) {
    return <div className="empty-state">No code generations yet. Enter a prompt and click Generate.</div>
  }

  return (
    <div className="coding-assistant">
      <h2>AI Coding Assistant</h2>
      
      {/* Language Selection */}
      <div className="language-selector">
        <label>Language:</label>
        <select
          value={selectedLanguage}
          onChange={(e) => setSelectedLanguage(e.target as HTMLSelectElement).value as string>
        >
          <option value="python">Python</option>
          <option value="javascript">JavaScript</option>
          <option value="typescript">TypeScript</option>
          <option value="java">Java</option>
          <option value="html">HTML</option>
          <option value="css">CSS</option>
        </select>
      </div>

      {/* Prompt Input */}
      <div className="prompt-input">
        <label>Prompt:</label>
        <textarea
          value={currentPrompt}
          onChange={(e) => setCurrentPrompt(e.target.value)}
          placeholder="Enter a description of the code you want to generate..."
          rows={3}
          disabled={isGenerating}
        ></textarea>
      </div>

      {/* Generate Button */}
      <div className="generate-btn">
        <button onClick={generateCode} disabled={isGenerating}>
          {isGenerating ? 'Generating...' : 'Generate Code'}
        </button>
      </div>

      {/* Generated Codes History */}
      <div className="generations-history">
        {generations.map((gen) => (
          <div key={gen.id} className="generation-card" style={{ marginBottom: '16px', padding: '16px', border: '1px solid #e2e8f0', borderRadius: 8 }}>
            <div className="generation-header">
              <span>{gen.language}</span>
              <span>{new Date(gen.generated_at).toLocaleDateString()}</span>
            </div>
            <div className="prompt-text"><strong>Prompt:</strong> {gen.prompt}</div>
            <div className="code-display"><strong>Code:</strong> {gen.code}</div>
          </div>
        ))}
      </div>
    </div>
  )
}

export default CodingAssistant
