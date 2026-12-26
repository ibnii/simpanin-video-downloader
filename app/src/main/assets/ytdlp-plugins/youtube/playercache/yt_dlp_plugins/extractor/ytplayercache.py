"""Keeps the prepared YouTube player between runs, because preparing it takes a phone over ten seconds."""
try:
    from yt_dlp.extractor.youtube.jsc._builtin.ejs import EJSBaseJCP
    EJSBaseJCP._ENABLE_PREPROCESSED_PLAYER_CACHE = True
except ImportError:
    pass  # An internal detail of yt-dlp that may move; lookups are then slower but still work.
