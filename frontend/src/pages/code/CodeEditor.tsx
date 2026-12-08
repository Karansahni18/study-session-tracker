import { useEffect, useState } from 'react'
import * as monaco from 'monaco-editor'
import Editor, { loader } from '@monaco-editor/react'
import EditorWorker from 'monaco-editor/editor/editor.worker?worker'
import TsWorker from 'monaco-editor/language/typescript/ts.worker?worker'
import { Spinner } from '../../components/ui'
import type { CodeLanguage } from '../../lib/types'

// Monaco is bundled with the app (no CDN), and its background workers are started from local files.
self.MonacoEnvironment = {
  getWorker: (_workerId: string, label: string) => (label === 'typescript' || label === 'javascript' ? new TsWorker() : new EditorWorker()),
}
loader.config({ monaco })

const MONACO_LANGUAGE: Record<CodeLanguage, string> = {
  PYTHON: 'python',
  PYTHON_ML: 'python',
  JAVA: 'java',
  CPP: 'cpp',
  C: 'c',
  JAVASCRIPT: 'javascript',
  GO: 'go',
}

/** Follows the app's light/dark switch, which toggles a class on <html>. */
function useDarkMode(): boolean {
  const [dark, setDark] = useState(() => document.documentElement.classList.contains('dark'))
  useEffect(() => {
    const observer = new MutationObserver(() => setDark(document.documentElement.classList.contains('dark')))
    observer.observe(document.documentElement, { attributes: true, attributeFilter: ['class'] })
    return () => observer.disconnect()
  }, [])
  return dark
}

export function CodeEditor({ language, value, onChange }: { language: CodeLanguage; value: string; onChange: (code: string) => void }) {
  const dark = useDarkMode()

  return (
    <Editor
      height="100%"
      language={MONACO_LANGUAGE[language]}
      theme={dark ? 'vs-dark' : 'vs'}
      value={value}
      onChange={(next) => onChange(next ?? '')}
      loading={<Spinner label="Loading editor" />}
      options={{
        fontSize: 14,
        minimap: { enabled: false },
        scrollBeyondLastLine: false,
        automaticLayout: true,
        tabSize: 4,
        padding: { top: 12 },
        ariaLabel: 'Code editor',
      }}
    />
  )
}
