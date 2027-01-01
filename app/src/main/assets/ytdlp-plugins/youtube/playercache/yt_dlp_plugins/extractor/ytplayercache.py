"""Keeps the prepared YouTube player between runs, because preparing it takes a phone over ten seconds."""
import functools

try:
    from yt_dlp.extractor.youtube.jsc._builtin.ejs import EJSBaseJCP
    EJSBaseJCP._ENABLE_PREPROCESSED_PLAYER_CACHE = True
except ImportError:
    pass  # An internal detail of yt-dlp that may move; lookups are then slower but still work.


def _keep_timestamp(method):
    @functools.wraps(method)
    def wrapper(self, *args, use_disk_cache=False, **kwargs):
        return method(self, *args, use_disk_cache=use_disk_cache or 'sts' in args[:2], **kwargs)
    return wrapper


try:
    # Without this number, yt-dlp fetches the whole player (3 MB) again just to read it from there.
    from yt_dlp.extractor.youtube import YoutubeIE
    YoutubeIE._load_player_data_from_cache = _keep_timestamp(YoutubeIE._load_player_data_from_cache)
    YoutubeIE._store_player_data_to_cache = _keep_timestamp(YoutubeIE._store_player_data_to_cache)
except (ImportError, AttributeError):
    pass
