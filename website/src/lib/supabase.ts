import type { SupabaseClient } from "@supabase/supabase-js"

const supabaseUrl = import.meta.env.VITE_SUPABASE_URL as string | undefined
const supabaseKey = (
  import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY ??
  import.meta.env.VITE_SUPABASE_ANON_KEY
) as string | undefined

export const isSupabaseConfigured = Boolean(supabaseUrl && supabaseKey)

let client: Promise<SupabaseClient | null> | null = null

/** Loads the Supabase client only when a signup is sent, so the landing page doesn't ship it up front. */
export function getSupabase(): Promise<SupabaseClient | null> {
  if (!isSupabaseConfigured) return Promise.resolve(null)
  client ??= import("@supabase/supabase-js").then(({ createClient }) => createClient(supabaseUrl!, supabaseKey!))
  return client
}
