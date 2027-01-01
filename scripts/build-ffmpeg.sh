#!/bin/bash
# Builds the FFmpeg in app/src/main/jniLibs: only the formats this app can meet, and no network, because yt-dlp
# downloads everything itself. The one in youtubedl-android is ten times larger.
#
# The files in the repository were made with NDK 29.0.14206865.
#
# Usage: ANDROID_NDK_HOME=<sdk>/ndk/<version> scripts/build-ffmpeg.sh [source folder]
# The sources are downloaded into the folder unless they are already there. Works on macOS and Linux.
set -euo pipefail

FFMPEG=ffmpeg-7.1.2.tar.xz
FFMPEG_SHA256=089bc60fb59d6aecc5d994ff530fd0dcb3ee39aa55867849a2bbc4e555f9c304
LAME=lame-3.100.tar.gz
LAME_SHA256=ddfe36cab873794038ae2c1210557ad34857a4b6bdc515785d1da9e175b1da1e
API=29

project=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
sources=${1:-$work}
tools=$(echo "${ANDROID_NDK_HOME:?}"/toolchains/llvm/prebuilt/*/bin)

fetch() {
    [ -f "$sources/$1" ] || curl -fsSL -o "$sources/$1" "$2"
    echo "$3  $sources/$1" | shasum -a 256 -c - >/dev/null
}

build() {
    local abi=$1 compiler=$2; shift 2
    local root=$work/$abi cc=$tools/$compiler$API-clang
    mkdir -p "$root/lame" "$root/ffmpeg"
    tar xf "$sources/$LAME" -C "$root/lame" --strip-components 1
    tar xf "$sources/$FFMPEG" -C "$root/ffmpeg" --strip-components 1

    # LAME is older than 64-bit Android. Its name for the system only has to say that this is not the computer itself.
    cd "$root/lame"
    ./configure --host=arm-linux --prefix="$root/out" --enable-static --disable-shared --disable-frontend --disable-decoder \
        CC="$cc" AR="$tools/llvm-ar" RANLIB="$tools/llvm-ranlib" \
        CFLAGS="-Os -fPIC -ffunction-sections -fdata-sections -Wno-implicit-function-declaration"
    make -j4
    make install

    # The decoders for video only read the size and the color format, which an MP4 file has to mention.
    cd "$root/ffmpeg"
    ./configure --target-os=android "$@" --enable-cross-compile --cc="$cc" --ar="$tools/llvm-ar" --nm="$tools/llvm-nm" \
        --ranlib="$tools/llvm-ranlib" --strip="$tools/llvm-strip" \
        --enable-gpl --enable-small --enable-pic --disable-static --enable-shared --build-suffix=_simpanin \
        --disable-doc --disable-debug --disable-autodetect --enable-zlib --enable-libmp3lame \
        --disable-everything --disable-avdevice --disable-postproc --disable-network --disable-ffplay \
        --enable-protocol=file,pipe,data,crypto,concat \
        --enable-demuxer=mov,matroska,mpegts,aac,mp3,ogg,wav,flac,flv,hls,concat,srt,webvtt,ass,ffmetadata \
        --enable-muxer=mp4,mov,ipod,matroska,webm,mp3,adts,ogg,opus,mpegts,srt,webvtt,ass,ffmetadata,null \
        --enable-decoder=h264,hevc,vp9,vp8,av1,aac,aac_latm,mp3,mp3float,opus,vorbis,flac,ac3,eac3,pcm_s16le,srt,subrip,webvtt,movtext,ass,ssa \
        --enable-encoder=libmp3lame,aac,movtext,srt,subrip,webvtt,ass,ssa,pcm_s16le \
        --enable-parser=aac,aac_latm,mpegaudio,opus,vorbis,flac,ac3,h264,hevc,av1,vp9,vp8 \
        --enable-bsf=aac_adtstoasc,h264_mp4toannexb,hevc_mp4toannexb,extract_extradata,vp9_superframe,vp9_superframe_split,av1_metadata,setts,null \
        --enable-filter=aresample,aformat,anull,null,abuffer,abuffersink,atrim,trim,format,volume \
        --extra-cflags="-I$root/out/include -ffunction-sections -fdata-sections" \
        --extra-ldflags="-L$root/out/lib -Wl,--gc-sections -Wl,-z,max-page-size=16384" \
        --extra-libs=-lm
    # Android installs the libraries next to the programs. Only programs look there, and they load every library. Not
    # through configure, which would expand the dollar sign.
    sed "s/^LDEXEFLAGS=.*/& -Wl,-rpath,'\$\$ORIGIN'/" ffbuild/config.mak > config.mak.new && mv config.mak.new ffbuild/config.mak
    # FFmpeg prints its options, and they name folders of this computer.
    sed 's/^#define FFMPEG_CONFIGURATION .*/#define FFMPEG_CONFIGURATION "scripts\/build-ffmpeg.sh"/' config.h > config.h.new && mv config.h.new config.h
    make -j5 ffmpeg ffprobe

    local target=$project/app/src/main/jniLibs/$abi
    mkdir -p "$target"
    for program in ffmpeg ffprobe; do cp "$program" "$target/lib$program.so"; done
    for library in avcodec avfilter avformat avutil swresample swscale; do
        cp -L "lib$library/lib${library}_simpanin.so" "$target/"
        "$tools/llvm-strip" "$target/lib${library}_simpanin.so"
    done
    chmod 644 "$target"/*
}

fetch "$FFMPEG" "https://ffmpeg.org/releases/$FFMPEG" "$FFMPEG_SHA256"
fetch "$LAME" "https://downloads.sourceforge.net/project/lame/lame/3.100/$LAME" "$LAME_SHA256"

build arm64-v8a aarch64-linux-android --arch=aarch64 >"$work/arm64.log" 2>&1 & first=$!
build armeabi-v7a armv7a-linux-androideabi --arch=arm --cpu=armv7-a --enable-thumb >"$work/arm32.log" 2>&1 & second=$!
wait $first || { tail -30 "$work/arm64.log"; exit 1; }
wait $second || { tail -30 "$work/arm32.log"; exit 1; }
ls -l "$project"/app/src/main/jniLibs/*
