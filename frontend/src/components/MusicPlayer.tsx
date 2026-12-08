import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Music, Pause, Play, SkipBack, SkipForward, Volume2, X } from 'lucide-react'
import { api } from '../lib/api'
import { cx } from '../lib/format'
import type { SpotifyStatus } from '../lib/types'
import { Alert, Button, Input, Spinner } from './ui'

/** Spotify's own editorial playlists for studying. */
const FOCUS_PLAYLISTS = [
  { id: '37i9dQZF1DWWQRwui0ExPn', name: 'lofi beats' },
  { id: '37i9dQZF1DWZeKCadgRdKQ', name: 'Deep Focus' },
  { id: '37i9dQZF1DX4sWSpwq3LiO', name: 'Peaceful Piano' },
  { id: '37i9dQZF1DWXLeA8Omikj7', name: 'Brain Food' },
  { id: '37i9dQZF1DX9sIqqvKsjG8', name: 'Instrumental Study' },
]

interface SpotifyItem {
  type: string
  id: string
}

/** Accepts a link copied from Spotify ("https://open.spotify.com/playlist/...") or a "spotify:playlist:..." URI. */
function parseSpotifyLink(text: string): SpotifyItem | null {
  const match = /open\.spotify\.com\/(?:intl-[a-z-]+\/)?(playlist|album|track|artist|show|episode)\/([A-Za-z0-9]+)/.exec(text) ?? /spotify:(playlist|album|track|artist|show|episode):([A-Za-z0-9]+)/.exec(text)
  return match ? { type: match[1], id: match[2] } : null
}

/* The parts of Spotify's Web Playback SDK this player uses. */
interface SdkTrack {
  name: string
  artists: { name: string }[]
  album: { images: { url: string }[] }
}
interface SdkState {
  paused: boolean
  track_window: { current_track: SdkTrack | null }
}
interface SdkPlayer {
  connect(): Promise<boolean>
  disconnect(): void
  togglePlay(): Promise<void>
  nextTrack(): Promise<void>
  previousTrack(): Promise<void>
  setVolume(volume: number): Promise<void>
  activateElement(): Promise<void>
  addListener(event: 'ready' | 'not_ready', callback: (data: { device_id: string }) => void): void
  addListener(event: 'player_state_changed', callback: (state: SdkState | null) => void): void
  addListener(event: 'initialization_error' | 'authentication_error' | 'account_error' | 'playback_error', callback: (error: { message: string }) => void): void
}
declare global {
  interface Window {
    Spotify?: { Player: new (options: { name: string; getOAuthToken: (callback: (token: string) => void) => void; volume: number }) => SdkPlayer }
    onSpotifyWebPlaybackSDKReady?: () => void
  }
}

const fetchToken = () => api<{ accessToken: string }>('/api/spotify/token').then((result) => result.accessToken)

/** Loads Spotify's player script once and resolves when it is ready to use. */
let sdkLoading: Promise<void> | null = null
function loadSdk(): Promise<void> {
  if (window.Spotify) return Promise.resolve()
  if (!sdkLoading) {
    sdkLoading = new Promise((resolve, reject) => {
      window.onSpotifyWebPlaybackSDKReady = () => resolve()
      const script = document.createElement('script')
      script.src = 'https://sdk.scdn.co/spotify-player.js'
      script.async = true
      script.onerror = () => reject(new Error('Could not load the Spotify player'))
      document.body.appendChild(script)
    })
  }
  return sdkLoading
}

/** Full playback for a connected Premium account: this browser tab becomes a Spotify device. */
function PremiumPlayer({ onUnavailable }: { onUnavailable: (reason: string) => void }) {
  const player = useRef<SdkPlayer | null>(null)
  const [deviceId, setDeviceId] = useState<string | null>(null)
  const [state, setState] = useState<SdkState | null>(null)
  const [volume, setVolume] = useState(0.5)
  const [error, setError] = useState('')
  const [link, setLink] = useState('')

  const { data: playlists } = useQuery({
    queryKey: ['spotify-playlists'],
    // Asked of Spotify directly with the short-lived token; the server is not involved.
    queryFn: async () => {
      const response = await fetch('https://api.spotify.com/v1/me/playlists?limit=30', { headers: { Authorization: `Bearer ${await fetchToken()}` } })
      if (!response.ok) throw new Error('Could not load your playlists')
      const body = (await response.json()) as { items: ({ id: string; name: string } | null)[] }
      return body.items.filter((item): item is { id: string; name: string } => !!item)
    },
    retry: false,
    staleTime: 10 * 60_000,
  })

  useEffect(() => {
    let cancelled = false
    loadSdk()
      .then(() => {
        if (cancelled || !window.Spotify) return
        const created = new window.Spotify.Player({
          name: 'Study Session Tracker',
          getOAuthToken: (callback) => void fetchToken().then(callback).catch(() => onUnavailable('Your Spotify connection has expired. Reconnect it in Settings.')),
          volume: 0.5,
        })
        created.addListener('ready', ({ device_id }) => setDeviceId(device_id))
        created.addListener('not_ready', () => setDeviceId(null))
        created.addListener('player_state_changed', setState)
        created.addListener('initialization_error', ({ message }) => onUnavailable(`This browser cannot run the Spotify player (${message}).`))
        created.addListener('authentication_error', () => onUnavailable('Your Spotify connection has expired. Reconnect it in Settings.'))
        created.addListener('account_error', () => onUnavailable('Spotify only allows in-site playback for Premium accounts.'))
        created.addListener('playback_error', ({ message }) => setError(message))
        void created.connect()
        player.current = created
      })
      .catch((failure: Error) => onUnavailable(failure.message))
    return () => {
      cancelled = true
      player.current?.disconnect()
      player.current = null
    }
  }, [onUnavailable])

  async function playItem(item: SpotifyItem) {
    if (!deviceId) return
    setError('')
    // Browsers only allow sound after a click; this tells the SDK the click happened.
    await player.current?.activateElement()
    const uri = `spotify:${item.type}:${item.id}`
    const response = await fetch(`https://api.spotify.com/v1/me/player/play?device_id=${deviceId}`, {
      method: 'PUT',
      headers: { Authorization: `Bearer ${await fetchToken()}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(item.type === 'track' ? { uris: [uri] } : { context_uri: uri }),
    })
    if (!response.ok) setError(response.status === 403 ? 'Spotify refused to play that here.' : 'Could not start playback. Try again.')
  }

  function submitLink(event: FormEvent) {
    event.preventDefault()
    const item = parseSpotifyLink(link)
    if (!item) return setError('That does not look like a Spotify link.')
    setLink('')
    void playItem(item)
  }

  const track = state?.track_window.current_track
  const choices = [...(playlists ?? []), ...FOCUS_PLAYLISTS.filter((focus) => !playlists?.some((own) => own.id === focus.id))]

  return (
    <div className="space-y-3">
      {!deviceId ? (
        <Spinner label="Starting the Spotify player" />
      ) : (
        <>
          <div className="flex items-center gap-3">
            {track?.album.images[0] ? <img src={track.album.images[0].url} alt="" className="size-14 rounded-lg" /> : <div className="flex size-14 items-center justify-center rounded-lg bg-surface-2 text-muted"><Music className="size-6" /></div>}
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-medium">{track?.name ?? 'Nothing playing'}</p>
              <p className="truncate text-xs text-muted">{track ? track.artists.map((artist) => artist.name).join(', ') : 'Pick a playlist below'}</p>
            </div>
          </div>

          <div className="flex items-center gap-1">
            <button type="button" aria-label="Previous track" onClick={() => void player.current?.previousTrack()} className="rounded-lg p-2 text-muted hover:bg-surface-2 hover:text-text">
              <SkipBack className="size-4" />
            </button>
            <button type="button" aria-label={state?.paused === false ? 'Pause' : 'Play'} disabled={!track} onClick={() => void player.current?.togglePlay()} className="rounded-full bg-primary p-2.5 text-white disabled:opacity-50 dark:text-[#0d1017]">
              {state?.paused === false ? <Pause className="size-4" /> : <Play className="size-4" />}
            </button>
            <button type="button" aria-label="Next track" onClick={() => void player.current?.nextTrack()} className="rounded-lg p-2 text-muted hover:bg-surface-2 hover:text-text">
              <SkipForward className="size-4" />
            </button>
            <Volume2 className="ml-2 size-4 text-muted" aria-hidden />
            <input
              type="range"
              aria-label="Volume"
              min={0}
              max={1}
              step={0.05}
              value={volume}
              onChange={(event) => {
                const next = Number(event.target.value)
                setVolume(next)
                void player.current?.setVolume(next)
              }}
              className="flex-1 accent-primary"
            />
          </div>

          {error && <Alert>{error}</Alert>}

          <ul className="max-h-44 space-y-0.5 overflow-y-auto">
            {choices.map((playlist) => (
              <li key={playlist.id}>
                <button type="button" onClick={() => void playItem({ type: 'playlist', id: playlist.id })} className="w-full truncate rounded-lg px-2 py-1.5 text-left text-sm hover:bg-surface-2">
                  {playlist.name}
                </button>
              </li>
            ))}
          </ul>

          <form onSubmit={submitLink} className="flex gap-2">
            <Input aria-label="Spotify link" placeholder="Or paste a Spotify link" value={link} onChange={(e) => setLink(e.target.value)} />
            <Button type="submit" variant="secondary" disabled={!link.trim()}>
              Play
            </Button>
          </form>
        </>
      )}
    </div>
  )
}

/** Spotify's embeddable player: works for everyone, with no account connection. */
function EmbedPlayer({ note }: { note?: string }) {
  const [item, setItem] = useState<SpotifyItem>({ type: 'playlist', id: FOCUS_PLAYLISTS[0].id })
  const [link, setLink] = useState('')
  const [error, setError] = useState('')

  function submitLink(event: FormEvent) {
    event.preventDefault()
    const parsed = parseSpotifyLink(link)
    if (!parsed) return setError('That does not look like a Spotify link.')
    setError('')
    setLink('')
    setItem(parsed)
  }

  return (
    <div className="space-y-3">
      {note && <p className="text-xs text-muted">{note}</p>}
      <div className="flex flex-wrap gap-1.5">
        {FOCUS_PLAYLISTS.map((playlist) => (
          <button
            key={playlist.id}
            type="button"
            aria-pressed={item.id === playlist.id}
            onClick={() => setItem({ type: 'playlist', id: playlist.id })}
            className={cx('rounded-full border px-2.5 py-1 text-xs font-medium', item.id === playlist.id ? 'border-primary bg-primary-soft text-primary' : 'border-border text-muted hover:bg-surface-2')}
          >
            {playlist.name}
          </button>
        ))}
      </div>
      <iframe
        key={`${item.type}-${item.id}`}
        title="Spotify player"
        src={`https://open.spotify.com/embed/${item.type}/${item.id}?utm_source=generator`}
        className="h-[232px] w-full rounded-xl border-0"
        allow="autoplay; clipboard-write; encrypted-media; fullscreen; picture-in-picture"
        loading="lazy"
      />
      <form onSubmit={submitLink} className="flex gap-2">
        <Input aria-label="Spotify link" placeholder="Paste any Spotify link" value={link} onChange={(e) => setLink(e.target.value)} />
        <Button type="submit" variant="secondary" disabled={!link.trim()}>
          Load
        </Button>
      </form>
      {error && <Alert>{error}</Alert>}
    </div>
  )
}

/**
 * The music button in the top bar and its panel. The panel stays mounted while closed, so music
 * keeps playing as you move around the app.
 */
export function MusicPlayer() {
  const [open, setOpen] = useState(false)
  const [everOpened, setEverOpened] = useState(false)
  const [fallback, setFallback] = useState('')

  const { data: status } = useQuery({ queryKey: ['spotify-status'], queryFn: () => api<SpotifyStatus>('/api/spotify/status'), enabled: everOpened, staleTime: 60_000 })
  const onUnavailable = useCallback((reason: string) => setFallback(reason), [])

  const premium = !!status?.connected && status.premium && !fallback
  const note = fallback || (status?.connected && !status.premium ? 'Your Spotify account is not Premium, so Spotify limits you to this embedded player.' : undefined)

  return (
    <div className="relative">
      <button
        type="button"
        aria-label="Music"
        aria-expanded={open}
        onClick={() => {
          setOpen((current) => !current)
          setEverOpened(true)
        }}
        className={cx('flex size-9 items-center justify-center rounded-lg hover:bg-surface-2', open ? 'bg-primary-soft text-primary' : 'text-muted hover:text-text')}
      >
        <Music className="size-5" />
      </button>

      {everOpened && (
        <div className={cx('absolute right-0 z-30 mt-2 w-[min(92vw,22rem)] rounded-2xl border border-border bg-surface p-4 shadow-xl', !open && 'hidden')}>
          <div className="mb-3 flex items-center justify-between">
            <p className="font-semibold">Study music</p>
            <button type="button" aria-label="Hide the player (music keeps playing)" onClick={() => setOpen(false)} className="rounded-md p-1 text-muted hover:bg-surface-2 hover:text-text">
              <X className="size-4" />
            </button>
          </div>

          {!status ? <Spinner /> : premium ? <PremiumPlayer onUnavailable={onUnavailable} /> : <EmbedPlayer note={note} />}

          {status?.configured && !status.connected && (
            <p className="mt-3 text-xs text-muted">
              Have Spotify Premium?{' '}
              <Link to="/settings" onClick={() => setOpen(false)} className="font-medium text-primary hover:underline">
                Connect your account
              </Link>{' '}
              to play your own playlists in full.
            </p>
          )}
        </div>
      )}
    </div>
  )
}
