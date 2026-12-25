import React, { useState, useEffect } from 'react'
import axios from 'axios'

interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  created_at: string
}

interface AIResponse {
  code: string
  usage?: {
    prompt_tokens: number
    completion_tokens: number
    total_tokens: number
  }
  model: string
}

const AIChat: React.FC = () => {
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [currentMessage, setCurrentMessage] = useState('')
  const [selectedProvider, setSelectedProvider] = useState<'openai' | 'anthropic' | 'google' | 'deepseek' | 'mistral' | 'cohere' | 'xai' | 'qwen'>('openai')
  const [selectedModel, setSelectedModel] = useState('gpt-3.5-turbo')
  const [isGenerating, setIsGenerating] = useState(false)
  const [apiKey, setApiKey] = useState('')

  // Fetch available models for the selected provider
  useEffect(() => {
    const modelMap: Record<string, string> = {
      openai: 'gpt-3.5-turbo',
      anthropic: 'claude-3-haiku-20240307',
      google: 'gemini-pro',
      deepseek: 'deepseek-coder',
      mistral: 'mistral-large',
      cohere: 'command-r',
      xai: 'grok-beta',
      qwen: 'qwen-max'
    }
    setSelectedModel(modelMap[selectedProvider] || 'gpt-3.5-turbo')
  }, [selectedProvider])

  // Send message to AI
  const sendMessage = async () => {
    if (!currentMessage.trim() || isGenerating) return

    setIsGenerating(true)
    setMessages(prev => [...prev, { id: Date.now().toString(), role: 'user', content: currentMessage, created_at: new Date().toISOString() }])

    try {
      const response = await axios.post(
        '/api/generate-code',
        {
          description: currentMessage,
          language: 'python',
          provider: selectedProvider,
          model: selectedModel,
        },
        {
          baseURL: 'http://127.0.0.1:8000',
          withCredentials: true,
        }
      )

      const data = response.data as AIResponse
      setMessages(prev => [...prev, { id: Date.now().toString(), role: 'assistant', content: data.code || 'No code generated', created_at: new Date().toISOString() }])
    } catch (error: any) {
      setMessages(prev => [...prev, { id: Date.now().toString(), role: 'assistant', content: 'Error: ' + (error.response?.data?.detail || error.message), created_at: new Date().toISOString() }])
    } finally {
      setIsGenerating(false)
      setCurrentMessage('')
    }
  }

  return (
    <div className="ai-chat">
      <h2>AI Chat Workspace</h2>
      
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

      {/* API Key Input */}
      <div className="api-key-input">
        <label>API Key:</label>
        <input
          type="password"
          value={apiKey}
          onChange={(e) => setApiKey(e.target.value)}
          placeholder="Enter API key"
          disabled={isGenerating}
        />
      </div>

      {/* Chat Messages */}
      <div className="chat-messages" style={{ maxHeight: '400px', overflowY: 'auto', border: '1px solid #e2e8f0', borderRadius: 8, padding: 16, marginBottom: 16 }}>
        {messages.map((msg) => (
          <div key={msg.id} className={`message {msg.role}`}>
            <div className="message-content">{msg.content}</div>
            <div className="message-meta">{new Date(msg.created_at).toLocaleTimeString()}</div>
          </div>
        ))}
      </div>

      {/* Input Area */}
      <div className="input-area">
        <div className="input-wrapper">
          <input
            type="text"
            value={currentMessage}
            onChange={(e) => setCurrentMessage(e.target.value)}
            placeholder="Type a message..."
            disabled={isGenerating}
            style={{ flex: 1, padding: 10, border: '1px solid #ddd', borderRadius: 20, outline: 'none' }}
          />
          <button
            onClick={sendMessage}
            disabled={isGenerating || !currentMessage.trim()}
            style={{
              padding: '0 20px',
              background: '#3b82f6',
              color: 'white',
              border: 'none',
              borderRadius: 20,
              cursor: isGenerating ? 'not-allowed' : 'pointer',
            }}
          >
            {isGenerating ? 'Sending...' : 'Send'}
          </button>
        </input-wrapper>
      </div>
    </div>
  )
}

export default AIChat
