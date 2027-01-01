"""Reads a YouTube video without its player if that gives everything the watch page lists.

Working out the player takes a phone over ten seconds whenever YouTube has a new one, and only some of the clients that
yt-dlp asks need it. The others are refused for some videos, so then all of them are asked as usual.
"""
from yt_dlp.extractor.youtube import YoutubeIE
from yt_dlp.utils import ExtractorError, parse_qs, traverse_obj


class _NotEnough(Exception):
    """Not an ExtractorError, because yt-dlp would go on without this client."""


def _offers(response, is_usable=lambda _: True):
    return {
        (f.get('height'), f.get('audioQuality'), traverse_obj(f, ('audioTrack', 'id')))
        for f in traverse_obj(response, ('streamingData', 'adaptiveFormats', lambda _, f: is_usable(f)))
    }


def _is_usable(f):
    return bool(
        f.get('url') and f.get('contentLength') and 'n' not in parse_qs(f['url'])
        # Parts of a live stream, and files whose pieces yt-dlp does not look up.
        and not f.get('targetDurationSec') and f.get('type') != 'FORMAT_STREAM_TYPE_OTF')


class _JslessFirstIE(YoutubeIE, plugin_name='jslessfirst'):
    _only_jsless = False
    _kept_answers = {}

    def _extract_player_responses(self, clients, *args, **kwargs):
        # yt-dlp's own list, so an update that changes it also changes what is asked here.
        jsless = [client for client in clients if client in getattr(self, '_DEFAULT_JSLESS_CLIENTS', ())]
        self._kept_answers = {}
        # The app names the clients after an address from here was refused.
        if jsless and len(jsless) < len(clients) and not self._configuration_arg('player_client'):
            self._only_jsless = True
            try:
                result = super()._extract_player_responses(jsless, *args, **kwargs)
                if not self._kept_answers:
                    raise _NotEnough('the answers were not checked')
                return result
            except Exception as e:  # Whatever an update of yt-dlp breaks here, the usual way may still work.
                self.write_debug(f'Asking all clients: {e!r}')
            finally:
                self._only_jsless = False
        return super()._extract_player_responses(clients, *args, **kwargs)

    def _extract_player_response(self, client, *args, **kwargs):
        if not self._only_jsless:
            if client in self._kept_answers:
                return self._kept_answers.pop(client)
            return super()._extract_player_response(client, *args, **kwargs)

        try:
            answer = super()._extract_player_response(client, *args, **kwargs)
        except ExtractorError as e:
            raise _NotEnough(f'{client} failed: {e}') from e
        self._kept_answers[client] = answer
        listed = _offers(kwargs.get('initial_pr'))
        if not listed:
            raise _NotEnough('the page lists no formats')
        if missing := listed - _offers(answer, _is_usable):
            raise _NotEnough(f'{client} lacks {missing}')
        return answer
