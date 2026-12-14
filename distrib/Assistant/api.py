# 3Denlive as a Python API, for the AI assistant (AssistantApi, AssistantCoder).
# The assistant writes a short Python function per task of the request with these functions; the application reads
# the calls in order and makes each one by the gestures of a user on the interface, checking each one on the project.
# Format (read by the application, keep it):
#   "# ==== <part>: <title> ====" starts a part of the interface; "def" at the left = a function of that part,
#   "class" = an object of the project, its "def" = its methods; the docstring after a "def" explains it and its
#   parameters; "Name = Literal[...]" = the values a parameter may take.
# Times are seconds of the montage. The objects of the project (medias, lines, clips) are given before the task as
# Python variables: use them, never their names as text.

# ==== project: The project (main toolbar: Open, Save, Undo) ====

def new_project(name: str) -> None:
    """Create a NEW project named NAME ("create a project X", "a new project X"): the project of now saved under
    that name."""

def open_project(name: str) -> None:
    """Open an EXISTING project NAME: one of `projects`, or the path of a .3De file."""

def save_project() -> None:
    """Save the project as it is (its name and folder kept). Only when the user asks to save."""

def save_project_as(name: str) -> None:
    """Save the project under another name NAME ("save it as X")."""

def undo(count: int = 1) -> None:
    """Undo the last change (COUNT changes)."""

def redo(count: int = 1) -> None:
    """Redo the last change undone."""

# ==== library: The library of medias (media list, at the left) ====

Layout = Literal["2d", "parallel", "crossed", "left_right", "anaglyph", "sound"]

def import_file(path: str, layout: Layout = "2d", right_path: str = None) -> Media:
    """Add a file of the disk to the library (not on the time lines). PATH: as the user wrote it. LAYOUT: "2d" an
    ordinary photo or video (also when nothing is said), "parallel" a 3D side by side (SBS) file, "crossed" side by
    side with the views crossed, "left_right" two files, one per eye (PATH the left one, RIGHT_PATH the right one),
    "anaglyph" a red / cyan 3D image, "sound" a music, a voice, a sound."""

def import_from_project(project: str, what: str) -> Media:
    """Add to the library a file of another project or folder. PROJECT: its name or path ("Demos/Remix"). WHAT: the
    file as the user says it ("the main video clip", "the original video")."""

def new_color_clip(color: str = "Black") -> Media:
    """Make a NEW plain color media in the library (not on the time lines). COLOR: a name (Black, White, Red, Blue,
    Green, Yellow, Orange, Gray...) or "#RRGGBB"."""

def new_3d_model(description: str) -> Media:
    """Build a NEW 3D object or 3D text in the 3D modeler, from DESCRIPTION: its shapes, texts, materials, colors, in
    English ("a red 3D title Bonjour", "the text 3Denlive in brushed aluminium inlaid in a light wooden board").
    Not the conversion of a photo or a video to 3D (Clip.convert_to_3d)."""

class Media:
    """A media of the library: video, photo, sound, color background, 3D model, shapes."""
    name: str
    kind: str          # "video, 2D", "video, 3D", "image, 2D", "sound", "3D model", "color background", "shapes"
    on_timeline: bool  # it has clips on the time lines

    def place(self, line: Line = None, start: float = None) -> Clip:
        """Put the media on the time lines: a NEW clip, returned (its fades, effects... are methods of that Clip). LINE:
        only when the user names a line or a place (none: the line the application chooses); a sound goes on a sound
        line (A1...), a video on a sound line gives its sound. START: seconds (none: where the application puts it); relative to another clip OTHER: right
        after it other.end, during its fade out other.end - other.fade_out, overlapping its end by N seconds
        other.end - N. A clip already on the time lines is changed with its own methods (Clip.move), never placed
        again."""

    def spin(self, seconds_per_turn: float = 10) -> None:
        """A 3D model turns all the time around its vertical axis, one turn in SECONDS_PER_TURN, in all its clips
        ("turn all the time", "turn continuously")."""

    def edit_in_modeler(self, change: str) -> None:
        """Change the 3D model itself in the 3D modeler: its shapes, materials, colors, texts (CHANGE: the change asked,
        in English). Not a motion: turning all the time is spin(), a turn during a clip is Clip.rotate_3d(), another
        animation is Clip.animate_3d()."""

# ==== timeline: The time lines (at the bottom): lines and clips ====

class Line:
    """A line of the time lines. Video lines: V1 at the bottom (under the others, the background), V2 above it, V3...
    (higher = in front). Sound lines: A1, A2..."""
    name: str
    audio: bool
    clips: list

def new_line(above: Line = None, below: Line = None, audio: bool = False) -> Line:
    """Add a NEW empty line, for "between V1 and V2" (new_line(above=V1)), "on a new line", "above / below all the
    others": just above ABOVE, or just below BELOW, else on top of the lines of its kind (AUDIO: a sound line). The
    lines are named again by their place afterwards (the new line between V1 and V2 becomes V2). Returns the new
    line."""

def add_background(color: str = "Black") -> Clip:
    """A plain color background under everything, for the whole montage: a color clip on V1 (a line added under the
    others when V1 holds clips). COLOR: a name or "#RRGGBB"."""

class Clip:
    """A clip: a media placed on a line. Its times in seconds of the montage."""
    media: Media
    line: Line
    start: float
    end: float
    duration: float
    fade_in: float
    fade_out: float
    effects: list      # the names of its effects ("BrightnessContrast", "Speed"...)

    def move(self, line: Line = None, start: float = None) -> None:
        """Move the clip to another LINE and / or make it start at START seconds. Relative to another clip OTHER:
        right after it: start=other.end; during its fade out: start=other.end - other.fade_out; overlapping its end
        by N seconds: start=other.end - N."""

    def set_duration(self, seconds: float) -> None:
        """The clip lasts SECONDS: shorten it, limit it to N seconds, make it N seconds long."""

    def set_end(self, at: float) -> None:
        """The clip ends at AT seconds of the montage."""

    def skip_start(self, seconds: float) -> None:
        """The clip starts SECONDS inside its media: its beginning trimmed, its place on the line kept."""

    def fade_in(self, seconds: float = 1) -> None:
        """A fade in at the start of the clip (it appears), lasting SECONDS."""

    def fade_out(self, seconds: float = 1) -> None:
        """A fade out at the end of the clip (it disappears), lasting SECONDS."""

    def cut(self, at: float) -> Clip:
        """Cut the clip in two at AT seconds of the montage. Returns the second part."""

    def delete(self) -> None:
        """Delete the clip from the time lines (its media stays in the library)."""

    def adjust(self, setting: Setting, direction: Direction, amount: Amount = "clearly") -> None:
        """Change the image or the sound of the clip by an amount said in words. SETTING: "brightness" (more =
        brighter, less = darker), "contrast", "saturation" (more = more vivid colors, less = duller), "warmth"
        (more = warmer, orange; less = cooler, blue), "vibrance" (livelier colors, skin tones kept), "sharpness"
        (more = sharper, crisper), "volume" (more = louder, less = quieter). AMOUNT: "a little" (slightly, a bit),
        "clearly" (also when nothing is said), "much" (very, a lot, too dull, too dark)."""

    def black_and_white(self) -> None:
        """The image of the clip in black and white (no colors)."""

    def mute(self) -> None:
        """No sound for the clip (volume 0)."""

    def set_speed(self, percent: float) -> None:
        """The speed of the clip in percent: 50 = half speed (slow motion, slowed down by half), 200 = twice as fast."""

    def convert_to_3d(self) -> None:
        """Convert a 2D photo or video to 3D: relief from a depth map computed by an AI."""

    def add_effect(self, name: EffectName) -> Effect:
        """Add an effect (a processor of the library) to the clip, for what the methods above do not do. NAME:
        "Vignette" (dark corners), "Grain" (film grain), "Smoothing" (softer skin, less noise), "Pixelize",
        "Curves" (tone curves, presets: vintage, negative...), "ColorBalance", "StereoAligner" (align the two views,
        move the screen plane: the image more in front of / behind the screen), "Placer" (move or resize the image
        in the frame, picture in picture), "Cropper" (crop the edges), "Transparency", "Chromakey" (green screen),
        "Framing" (a frame around the image), "Subtitles" (from a .srt file), "Equalizer", "Loudness"."""

    def animate_3d(self, change: str) -> None:
        """An animation of the 3D model of the clip that is not a turn (toward the viewer and back, a move, a growth),
        made with key frames on the interface. CHANGE: the animation asked, in English, with its times. A turn, a
        somersault: rotate_3d()."""

    def rotate_3d(self, degrees: float = 360, axis: Axis = "y") -> None:
        """The 3D model of the clip turns by DEGREES over the duration of the clip (360 = one turn, 720 = two).
        AXIS: "y" around itself, its vertical axis (the usual turn); "x" a somersault, a salto, a forward flip; "z"
        like a wheel facing the viewer."""

Setting = Literal["brightness", "contrast", "saturation", "warmth", "vibrance", "sharpness", "volume"]
Direction = Literal["more", "less"]
Amount = Literal["a little", "clearly", "much"]  # ordered
Axis = Literal["x", "y", "z"]
EffectName = Literal["Vignette", "Grain", "Smoothing", "Pixelize", "Curves", "ColorBalance", "StereoAligner", "Placer",
                     "Cropper", "Transparency", "Chromakey", "Framing", "Subtitles", "Equalizer", "Loudness"]

class Effect:
    """An effect of a clip (a processor of its panel)."""
    name: str

    def configure(self, change: str) -> None:
        """Set the effect for CHANGE, in English ("smaller, in the bottom right corner", "the screen plane further
        back"): its sliders are chosen from its documentation."""

# ==== monitor: The monitor and the time cursor ====

def set_time(seconds: float) -> None:
    """Put the time cursor at SECONDS of the montage."""

# ==== other: What the functions above do not do ====

def answer(question: str) -> None:
    """Answer a question of the user about the application ("how do I...", "what is...", "why..."), a greeting: from
    the documentation, nothing changed. QUESTION in English."""

def find_file(description: str) -> str:
    """Find a file or a project on the disk from DESCRIPTION, in English ("the project about the sea", "a photo of a
    dog"). Returns its path."""

def do_in_interface(task: str) -> None:
    """A task none of the functions above does (render the montage to a video file, the AI generators of music,
    sounds, videos, a setting of the application): done step by step on the interface. TASK in English, with its
    details."""
