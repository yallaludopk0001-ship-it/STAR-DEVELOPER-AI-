import React, { useState, useEffect } from 'react'
import axios from 'axios'

interface CodeGeneration {
  id: string
  prompt: string
  language: string
  code: string
  generated_at: string
  provider: string
  model: string
}

const CodingAssistant: React.FC = () => {
  const [generations, setGenerations] = useState<CodeGeneration[]>([])
  const [currentPrompt, setCurrentPrompt] = useState('')
  const [selectedLanguage, setSelectedLanguage] = useState<'python' | 'javascript' | 'typescript' | 'java' | 'html' | 'css'>('python')
  const [selectedProvider, setSelectedProvider] = useState<'openai' | 'anthropic' | 'google' | 'deepseek' | 'mistral' | 'cohere' | 'xai' | 'qwen'>('openai')
  const [selectedModel, setSelectedModel] = useState('gpt-3.5-turbo')
  const [isGenerating, setIsGenerating] = useState(false)

  // Fetch generation history
  useEffect(() => {
    const loadGenerations = async () => {
      try {
        const response = await axios.get('/api/generate-code', {
          baseURL: 'http://127.0.0.1:8000',
          params: { language: selectedLanguage, provider: selectedProvider },
          withCredentials: true
        })
        setGenerations(response.data.generations || [])
      } catch (error) {
        console.error('Failed to load generations:', error)
      }
    }

    loadGenerations()
  }, [selectedLanguage, selectedProvider])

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
        generated_at: new Date().toISOString(),
        provider: selectedProvider,
        model: selectedModel
      }
    ])

    try {
      const response = await axios.post(
        '/api/generate-code',
        {
          description: currentPrompt,
          language: selectedLanguage,
          provider: selectedProvider,
          model: selectedModel,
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
          { ...prev[last], code: response.data.code || 'No code generated', generated_at: new Date().toISOString(), provider: selectedProvider, model: selectedModel }
        ]
      })
    } catch (error) {
      // Update the last generation with error
      setGenerations(prev => {
        const last = prev.length - 1
        return [
          ...prev.slice(0, last),
          { ...prev[last], code: 'Error: ' + (error.response?.data || error.message), generated_at: new Date().toISOString(), provider: selectedProvider, model: selectedModel }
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
          onChange={(e) => setSelectedLanguage(e.target.value as string)}
        >
          <option value="python">Python</option>
          <option value="javascript">JavaScript</option>
          <option value="typescript">TypeScript</option>
          <option value="java">Java</option>
          <option value="html">HTML</option>
          <option value="css">CSS</option>
        </select>
      </div>

      {/* Provider Selection */}
      <div className="provider-selector">
        <label>Provider:</label>
        <select
          value={selectedProvider}
          onChange={(e) => setSelectedProvider(e.target.value as string)}
        >
          <option value="openai">OpenAI</option>
          <option value="anthropic">Anthropic</option>
          <option value="google">Google AI</option>
          <option value="deepseek">DeepSeek</option>
          <option value="mistral">Mistral AI</option>
          <option value="cohere">Cohere</option>
          <option value="xai">xAI</option>
          <option value="qwen">Qwen</option>
        </select>
      </div>

      {/* Model Selection */}
      <div className="model-selector">
        <label>Model:</label>
        <select value={selectedModel} onChange={(e) => setSelectedModel(e.target.value as string)}>
          <option value="gpt-3.5-turbo">gpt-3.5-turbo</option>
          <option value="gpt-4">gpt-4</option>
          <option value="claude-3-haiku-20240307">claude-3-haiku-20240307</option>
          <option value="gemini-pro">gemini-pro</option>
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
              <span>{gen.language} - {gen.provider}</span>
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
