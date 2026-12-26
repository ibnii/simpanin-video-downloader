from yt_dlp.extractor.tiktok import TikTokIE
from yt_dlp.utils import int_or_none, traverse_obj, url_or_none


class TikTokPhotoIE(TikTokIE):
    """Exposes the images of a TikTok photo post as thumbnails with ids photo-1, photo-2, ..."""
    IE_NAME = 'tiktok:photo'
    _VALID_URL = r'https?://(?:www\.|m\.)?tiktok\.com/@(?P<user_id>[\w.-]+)?/photo/(?P<id>\d+)'
    _EMBED_REGEX = []
    _TESTS = []

    def _parse_aweme_video_web(self, aweme_detail, webpage_url, video_id, extract_flat=False):
        info = super()._parse_aweme_video_web(aweme_detail, webpage_url, video_id, extract_flat)
        photos = []
        for image in traverse_obj(aweme_detail, ('imagePost', 'images', ..., {dict})):
            urls = traverse_obj(image, ('imageURL', 'urlList', ..., {url_or_none}))
            if urls:
                photos.append({
                    'id': f'photo-{len(photos) + 1}',
                    'url': next((u for u in urls if '.jpeg' in u or '.jpg' in u), urls[0]),
                    'width': int_or_none(image.get('imageWidth')),
                    'height': int_or_none(image.get('imageHeight')),
                    'preference': 0,
                })
        if photos:
            info['thumbnails'] = photos
        return info
