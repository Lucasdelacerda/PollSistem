import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, CheckCircle2, Pencil, Plus, Trash2 } from 'lucide-react'
import { api } from '../services/api'
import { useAuth } from '../context/AuthContext'
import { Button } from '../components/Button'

export function PollDetailPage() {
  const { pollId } = useParams()
  const navigate = useNavigate()
  const { user } = useAuth()
  const [poll, setPoll] = useState(null)
  const [results, setResults] = useState(null)
  const [selected, setSelected] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)
  const [editing, setEditing] = useState(false)
  const [editForm, setEditForm] = useState(null)
  const [saving, setSaving] = useState(false)
  const [deleting, setDeleting] = useState(false)

  useEffect(() => {
    Promise.all([api.getPoll(pollId), api.getResults(pollId)])
      .then(([pollData, resultsData]) => {
        setPoll(pollData)
        setResults(resultsData)
      })
      .catch((exception) => setError(exception.message))
      .finally(() => setLoading(false))
  }, [pollId])

  const vote = async () => {
    if (!user) return
    setError('')
    try {
      const updated = await api.vote(pollId, selected)
      setResults(updated)
    } catch (exception) {
      setError(exception.message)
    }
  }

  const startEditing = () => {
    setEditForm({
      title: poll.title,
      question: poll.question,
      options: poll.options.map(({ id, text }) => ({ id, text })),
    })
    setEditing(true)
    setError('')
  }

  const updateOption = (index, text) => {
    setEditForm((current) => ({
      ...current,
      options: current.options.map((option, optionIndex) => (
        optionIndex === index ? { ...option, text } : option
      )),
    }))
  }

  const addOption = () => {
    setEditForm((current) => ({
      ...current,
      options: [...current.options, { id: null, text: '' }],
    }))
  }

  const removeOption = (index) => {
    setEditForm((current) => ({
      ...current,
      options: current.options.filter((_, optionIndex) => optionIndex !== index),
    }))
  }

  const savePoll = async (event) => {
    event.preventDefault()
    setError('')
    setSaving(true)
    try {
      const updatedPoll = await api.updatePoll(pollId, editForm)
      setPoll(updatedPoll)
      setSelected(null)
      setResults(await api.getResults(pollId))
      setEditing(false)
    } catch (exception) {
      setError(exception.message)
    } finally {
      setSaving(false)
    }
  }

  const deletePoll = async () => {
    if (!window.confirm('Tem certeza que deseja excluir esta enquete?')) return
    setError('')
    setDeleting(true)
    try {
      await api.deletePoll(pollId)
      navigate('/')
    } catch (exception) {
      setError(exception.message)
      setDeleting(false)
    }
  }

  const isOwner = user && poll?.userId === user.id

  if (loading) return <main className="min-h-screen px-4 pt-28 text-sm text-zinc-500">Carregando enquete...</main>
  if (error && !poll) return <main className="min-h-screen px-4 pt-28"><p className="mx-auto max-w-2xl rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">{error}</p></main>

  return (
    <main className="min-h-screen px-4 pb-16 pt-28 sm:px-6">
      <div className="mx-auto max-w-3xl">
        <Link to="/" className="mb-5 inline-flex items-center gap-2 text-sm font-semibold text-zinc-500 hover:text-violet-700">
          <ArrowLeft size={16} /> Todas as enquetes
        </Link>

        <article className="rounded-3xl border border-violet-100 bg-white p-6 shadow-[0_18px_50px_-24px_rgba(124,58,237,0.28)] sm:p-9">
          {isOwner && !editing && (
            <div className="mb-5 flex justify-end gap-2">
              {poll.status === 'OPEN' && (
                <Button variant="secondary" onClick={startEditing}>
                  <Pencil size={16} /> Editar
                </Button>
              )}
              <Button variant="secondary" onClick={deletePoll} disabled={deleting}>
                <Trash2 size={16} /> {deleting ? 'Excluindo...' : 'Excluir'}
              </Button>
            </div>
          )}

          {editing && editForm ? (
            <form className="space-y-5" onSubmit={savePoll}>
              <h1 className="text-2xl font-bold tracking-tight text-zinc-950">Editar enquete</h1>
              <label className="block text-sm font-semibold text-zinc-800" htmlFor="edit-title">
                Título
                <input
                  id="edit-title"
                  required
                  value={editForm.title}
                  onChange={(event) => setEditForm({ ...editForm, title: event.target.value })}
                  className="mt-2 w-full rounded-xl border border-zinc-200 px-3.5 py-3 font-normal outline-none focus:border-violet-400 focus:ring-4 focus:ring-violet-100"
                />
              </label>
              <label className="block text-sm font-semibold text-zinc-800" htmlFor="edit-question">
                Pergunta
                <textarea
                  id="edit-question"
                  required
                  value={editForm.question}
                  onChange={(event) => setEditForm({ ...editForm, question: event.target.value })}
                  className="mt-2 w-full rounded-xl border border-zinc-200 px-3.5 py-3 font-normal outline-none focus:border-violet-400 focus:ring-4 focus:ring-violet-100"
                />
              </label>

              <div>
                <div className="mb-2 flex items-center justify-between">
                  <label className="text-sm font-semibold text-zinc-800">Opções</label>
                  <button type="button" onClick={addOption} className="flex items-center gap-1 text-xs font-semibold text-violet-600">
                    <Plus size={14} /> Adicionar
                  </button>
                </div>
                <div className="space-y-2">
                  {editForm.options.map((option, index) => (
                    <div key={option.id ?? `new-${index}`} className="flex gap-2">
                      <input
                        required
                        value={option.text}
                        onChange={(event) => updateOption(index, event.target.value)}
                        placeholder={`Opção ${index + 1}`}
                        className="min-w-0 flex-1 rounded-xl border border-zinc-200 px-3.5 py-3 text-sm outline-none focus:border-violet-400 focus:ring-4 focus:ring-violet-100"
                      />
                      {editForm.options.length > 2 && (
                        <button
                          type="button"
                          onClick={() => removeOption(index)}
                          className="grid size-12 shrink-0 place-items-center rounded-xl border border-zinc-200 text-zinc-400 hover:border-red-200 hover:text-red-600"
                          aria-label={`Remover opção ${index + 1}`}
                        >
                          <Trash2 size={16} />
                        </button>
                      )}
                    </div>
                  ))}
                </div>
                <p className="mt-2 text-xs text-zinc-500">
                  Alterar ou remover uma opção zera os votos dela. Opções não alteradas mantêm seus votos.
                </p>
              </div>

              {error && <p className="rounded-xl border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700">{error}</p>}
              <div className="flex gap-3">
                <Button type="submit" disabled={saving}>{saving ? 'Salvando...' : 'Salvar alterações'}</Button>
                <Button type="button" variant="secondary" onClick={() => setEditing(false)} disabled={saving}>
                  Cancelar
                </Button>
              </div>
            </form>
          ) : (
            <>
              <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${poll.status === 'OPEN' ? 'bg-violet-50 text-violet-700' : 'bg-zinc-100 text-zinc-600'}`}>
                {poll.status === 'OPEN' ? 'Enquete aberta' : poll.status}
              </span>
              <h1 className="mt-4 text-3xl font-bold tracking-tight text-zinc-950">{poll.title}</h1>
              <p className="mt-2 text-zinc-500">{poll.question}</p>

              {poll.status === 'OPEN' && (
                <div className="mt-8 space-y-3">
                  {poll.options.map((option) => (
                    <button
                      key={option.id}
                      type="button"
                      onClick={() => setSelected(option.id)}
                      className={`flex w-full items-center justify-between rounded-xl border px-4 py-3.5 text-left text-sm font-semibold transition ${selected === option.id ? 'border-violet-500 bg-violet-50 text-violet-800 ring-4 ring-violet-100' : 'border-zinc-200 text-zinc-700 hover:border-violet-300'}`}
                    >
                      {option.text}
                      {selected === option.id && <CheckCircle2 size={18} />}
                    </button>
                  ))}

                  {user ? (
                    <Button onClick={vote} disabled={!selected} className="mt-4 w-full">Confirmar voto</Button>
                  ) : (
                    <Link to="/login"><Button className="mt-4 w-full">Entrar para votar</Button></Link>
                  )}
                </div>
              )}
            </>
          )}

          {error && !editing && <p className="mt-4 rounded-xl border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700">{error}</p>}

          {results && (
            <div className="mt-8 border-t border-zinc-100 pt-7">
              <div className="mb-4 flex items-center justify-between">
                <h2 className="font-bold text-zinc-900">Resultados</h2>
                <span className="text-sm text-zinc-500">{results.totalVotes} votos</span>
              </div>
              <div className="space-y-4">
                {results.ranking.map((option) => (
                  <div key={option.optionId}>
                    <div className="mb-1.5 flex justify-between text-sm">
                      <span className="font-medium text-zinc-700">{option.text}</span>
                      <span className="font-semibold text-violet-700">{option.percentage}%</span>
                    </div>
                    <div className="h-2 overflow-hidden rounded-full bg-violet-100">
                      <div className="h-full rounded-full bg-violet-600" style={{ width: `${option.percentage}%` }} />
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </article>
      </div>
    </main>
  )
}
