const canvas = document.getElementById('museumCanvas');
const ctx = canvas ? canvas.getContext('2d') : null;

const startBtn = document.getElementById('start-btn');
const introModal = document.getElementById('intro-modal');
const darknessOverlay = document.getElementById('darkness');
const gameWrapper = document.getElementById('game-wrapper');
const hudText = document.getElementById('hud-text');

let isPanicSequenceRunning = false;

// Κλείσιμο του Intro Modal όταν πατηθεί το κουμπί "Συνέχεια"
if (startBtn && introModal) {
    startBtn.addEventListener('click', () => {
        introModal.style.display = 'none';
        renderGame();
    });
}

/**
 * Αγχωτικό εφέ κλοπής: Τρέμουλο οθόνης, κόκκινα flashes και εμφάνιση του Modal συναγερμού
 */
let pendingIntroAlarm = null;

function triggerAlarmSequence(targetExhibit) {
    pendingIntroAlarm = targetExhibit;

    if (window.IntroCutscene) {
        window.IntroCutscene.requestAlarm(targetExhibit);
    }
}

function playAlarmEffects(targetExhibit) {
    if (isPanicSequenceRunning || roomConfig.alarmTriggered) return;
    isPanicSequenceRunning = true;
    targetExhibit.label = 'Ξίφος (ΚΛΑΠΗΚΕ!)';

    if (gameWrapper) gameWrapper.classList.add('panic-shake');
    if (darknessOverlay) darknessOverlay.classList.add('alarm-active');
    if (hudText) {
            hudText.innerHTML = '🔦 <b>Πτέρυγα Richelieu (Δωμάτιο 1)</b> | Πλησιάστε τα εκθέματα (⬆️ ⬇️ ⬅️ ➡️) &amp; πατήστε <b>I</b> για Πληροφορίες | Έξοδος: <b>Προς Πτέρυγα Sully</b>';
    }

    let flashes = 0;
    const panicInterval = setInterval(() => {
        renderGame();
        if (flashes % 2 === 0 && ctx) {
            ctx.fillStyle = 'rgba(255, 0, 0, 0.35)';
            ctx.fillRect(0, 0, roomConfig.width, roomConfig.height);
        }
        flashes++;

        if (flashes >= 6) {
            clearInterval(panicInterval);
            if (gameWrapper) gameWrapper.classList.remove('panic-shake');
            roomConfig.alarmTriggered = true;
            isPanicSequenceRunning = false;
            if (introModal) introModal.style.display = 'flex';
            renderGame();
        }
    }, 140);
}

/**
 * Υπολογίζει τη γωνία του φακού ανάλογα με την κατεύθυνση του παίκτη
 */
function getDirectionAngle(direction) {
    if (direction === 'down') return Math.PI / 2;
    if (direction === 'left') return Math.PI;
    if (direction === 'right') return 0;
    return -Math.PI / 2; // Προεπιλογή: Πάνω
}

let aimAngle = 0;
let hasPointerMoved = false;

window.addEventListener('mousemove', (e) => {
    if (!canvas || typeof playerState === 'undefined' || !playerState) return;

    const rect = canvas.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return;

    const scaleX = canvas.width / rect.width;
    const scaleY = canvas.height / rect.height;
    const mouseX = (e.clientX - rect.left) * scaleX;
    const mouseY = (e.clientY - rect.top) * scaleY;

    const centerX = playerState.x + playerState.size / 2;
    const centerY = playerState.y + playerState.size / 2;

    aimAngle = Math.atan2(mouseY - centerY, mouseX - centerX);
    hasPointerMoved = true;

    if (!isPanicSequenceRunning && !isIntroAutoWalking) {
        renderGame();
    }
});

let denonLasersDisabled = false;
window.addEventListener('lasers:disabled', () => {
    denonLasersDisabled = true;
    renderGame();
});

function isSullyRoom() {
    const path = (window.location.pathname || '').toLowerCase();
    return path.includes('sully') || String(window.CURRENT_ROOM_ID || document.body?.dataset?.roomId) === '2';
}

function isDenonRoom() {
    const path = (window.location.pathname || '').toLowerCase();
    return path.includes('denon') || String(window.CURRENT_ROOM_ID || document.body?.dataset?.roomId) === '3';
}

function getNearbySullyDoor() {
    if (!isSullyRoom() || !roomConfig || !Array.isArray(roomConfig.doors) || !playerState) return null;
    const px = playerState.x + playerState.size / 2;
    const py = playerState.y + playerState.size / 2;
    const maxDist = 75;

    for (const door of roomConfig.doors) {
        const dx = door.x + (door.width || 0) / 2;
        const dy = door.y + (door.height || 0) / 2;
        if (Math.hypot(px - dx, py - dy) <= maxDist) {
            return door;
        }
    }
    return null;
}

window.isNearSullyDoor = () => Boolean(getNearbySullyDoor());

function getDenonExhibitState(obs) {
    if (!isDenonRoom()) return null;
    const scannedIds = window.DenonQrScanner?.getStatus?.()?.scannedIds || [];
    const obsId = String(obs.id || '').toLowerCase();
    if (obs.collected || scannedIds.some(id => obsId.includes(id) || id.includes(obsId))) {
        return 'checked';
    }
    return denonLasersDisabled ? 'unlocked' : 'locked';
}

/**
 * Ζωγραφίζει τα αντικείμενα του δωματίου (σκοτεινά στο βάθος και φωτεινά μέσα στον φακό)
 */
function drawRoomElements(isLit) {
    const { width, height, wallThickness, obstacles, doors, alarmTriggered } = roomConfig;

    // 1. Δάπεδο
    ctx.fillStyle = isLit ? '#161622' : '#040407';
    ctx.fillRect(0, 0, width, height);

    // Πλακάκια δαπέδου
    ctx.strokeStyle = isLit ? '#232336' : '#07070c';
    ctx.lineWidth = 1;
    for (let x = wallThickness; x < width - wallThickness; x += 40) {
        ctx.beginPath();
        ctx.moveTo(x, wallThickness);
        ctx.lineTo(x, height - wallThickness);
        ctx.stroke();
    }
    for (let y = wallThickness; y < height - wallThickness; y += 40) {
        ctx.beginPath();
        ctx.moveTo(wallThickness, y);
        ctx.lineTo(width - wallThickness, y);
        ctx.stroke();
    }

    // 2. Τοίχοι
    ctx.fillStyle = isLit ? '#2d2d3d' : '#0a0a10';
    ctx.fillRect(0, 0, width, wallThickness);
    ctx.fillRect(0, height - wallThickness, width, wallThickness);
    ctx.fillRect(0, 0, wallThickness, height);
    ctx.fillRect(width - wallThickness, 0, wallThickness, height);

    // 3. Πόρτες (Μετά τον συναγερμό) — καθαρή ορατότητα σε όλα τα δωμάτια
    if (alarmTriggered) {
        doors.forEach(door => {
            ctx.save();

            const isLocked = Boolean(door.locked);
            ctx.fillStyle = isLit
                ? (isLocked ? '#2a1f16' : '#0f2e24')
                : (isLocked ? '#141010' : '#091f18');
            ctx.fillRect(door.x, door.y, door.width, door.height);

            // Σταθερό περίγραμμα υψηλής αντίθεσης (δεν χάνεται στο κόκκινο εφέ)
            ctx.shadowColor = isLocked ? 'rgba(230, 195, 106, 0.45)' : 'rgba(16, 185, 129, 0.55)';
            ctx.shadowBlur = isLit ? 12 : 6;
            ctx.strokeStyle = isLocked ? '#e6c36a' : '#10b981';
            ctx.lineWidth = 3;
            ctx.strokeRect(door.x, door.y, door.width, door.height);

            // Εσωτερική λεπτή γραμμή πλαισίου
            ctx.shadowBlur = 0;
            ctx.strokeStyle = isLocked ? 'rgba(255, 255, 255, 0.7)' : '#6ee7b7';
            ctx.lineWidth = 1.2;
            ctx.strokeRect(door.x + 4, door.y + 4, Math.max(0, door.width - 8), Math.max(0, door.height - 8));

            // Τα γράμματα στις πόρτες φαίνονται πάντα ευκρινώς
            ctx.fillStyle = isLit ? '#ffffff' : 'rgba(255, 255, 255, 0.65)';
            ctx.font = 'bold 12px sans-serif';
            ctx.textAlign = 'center';
            if (door.id === 'main-door') {
                ctx.fillText(door.label, door.x + door.width / 2, door.y - 8);
            } else {
                ctx.save();
                ctx.translate(door.x - 10, door.y + door.height / 2);
                ctx.rotate(-Math.PI / 2);
                ctx.fillText(door.label, 0, 0);
                ctx.restore();
            }

            ctx.restore();
        });
    }

    // 4. Εκθέματα
    // 4. Εκθέματα
    obstacles.forEach(obs => {
        if (!alarmTriggered && obs.hiddenBeforeAlarm) return;

        if (obs.collected) {
            ctx.save();
            // Διακριτικό διακεκομμένο πλαίσιο για άδεια προθήκη
            ctx.fillStyle = isLit ? 'rgba(52, 211, 153, 0.08)' : 'rgba(52, 211, 153, 0.03)';
            ctx.strokeStyle = isLit ? 'rgba(110, 231, 183, 0.45)' : 'rgba(52, 211, 153, 0.15)';
            ctx.lineWidth = 1.5;
            ctx.setLineDash([5, 4]);
            ctx.fillRect(obs.x, obs.y, obs.width, obs.height);
            ctx.strokeRect(obs.x, obs.y, obs.width, obs.height);
            ctx.setLineDash([]);

            if (isLit) {
                const cx = obs.x + obs.width / 2;
                const cy = obs.y + obs.height / 2 - 7;

                // Απαλός κύκλος badge
                ctx.beginPath();
                ctx.arc(cx, cy, 11, 0, Math.PI * 2);
                ctx.fillStyle = 'rgba(52, 211, 153, 0.18)';
                ctx.fill();
                ctx.strokeStyle = '#6ee7b7';
                ctx.lineWidth = 1.5;
                ctx.stroke();

                // Smooth vector τικ (με στρογγυλεμένες άκρες)
                ctx.beginPath();
                ctx.moveTo(cx - 5, cy);
                ctx.lineTo(cx - 1.5, cy + 3.5);
                ctx.lineTo(cx + 5.5, cy - 3.5);
                ctx.strokeStyle = '#a7f3d0';
                ctx.lineWidth = 2;
                ctx.lineCap = 'round';
                ctx.lineJoin = 'round';
                ctx.stroke();

                // Αχνό όνομα εκθέματος από κάτω
                ctx.fillStyle = 'rgba(167, 243, 208, 0.75)';
                ctx.font = '10px sans-serif';
                ctx.textAlign = 'center';
                ctx.fillText(obs.label, cx, obs.y + obs.height - 8);
            }
            ctx.restore();
            return;

        }

        const denonState = getDenonExhibitState(obs);

        if (denonState === 'locked') {
            ctx.fillStyle = isLit ? 'rgba(120, 30, 30, 0.35)' : 'rgba(25, 15, 20, 0.25)';
            ctx.strokeStyle = isLit ? 'rgba(239, 68, 68, 0.7)' : 'rgba(90, 20, 20, 0.35)';
        } else if (denonState === 'unlocked') {
            ctx.fillStyle = isLit ? 'rgba(197, 160, 89, 0.32)' : 'rgba(25, 22, 15, 0.25)';
            ctx.strokeStyle = isLit ? '#e6c36a' : 'rgba(90, 75, 40, 0.35)';
        } else if (denonState === 'checked') {
            ctx.fillStyle = isLit ? 'rgba(16, 185, 129, 0.25)' : 'rgba(10, 30, 22, 0.25)';
            ctx.strokeStyle = isLit ? '#10b981' : 'rgba(16, 185, 129, 0.35)';
        } else if (isLit) {
            ctx.fillStyle = alarmTriggered ? 'rgba(180, 40, 40, 0.35)' : 'rgba(197, 160, 89, 0.3)';
            ctx.strokeStyle = alarmTriggered ? '#ff4444' : '#e6c36a';
        } else {
            ctx.fillStyle = 'rgba(20, 20, 30, 0.25)';
            ctx.strokeStyle = alarmTriggered ? 'rgba(90, 15, 15, 0.35)' : 'rgba(60, 50, 30, 0.25)';
        }

        ctx.lineWidth = denonState === 'checked' ? 3 : 2;
        ctx.fillRect(obs.x, obs.y, obs.width, obs.height);
        ctx.strokeRect(obs.x, obs.y, obs.width, obs.height);

        if (isLit && obs.label) {
            ctx.fillStyle = denonState === 'locked' ? '#fca5a5' : (denonState === 'checked' ? '#6ee7b7' : '#ffffff');
            ctx.font = 'bold 11px sans-serif';
            ctx.textAlign = 'center';
            const prefix = denonState === 'locked' ? '🔒 ' : (denonState === 'checked' ? '✓ ' : '');
            ctx.fillText(prefix + obs.label, obs.x + obs.width / 2, obs.y + obs.height / 2 + 4);
        }
    });

}
function drawNetworkPlayer(player) {
    const size = player.size || 30;
    const x = player.x + size / 2;
    const y = player.y + size / 2;
    const color = window.PlayerColors.toHex(player.color);

    ctx.save();

    ctx.shadowColor = color;
    ctx.shadowBlur = 10;
    ctx.fillStyle = color;

    ctx.beginPath();
    ctx.arc(x, y, 8, 0, Math.PI * 2);
    ctx.fill();

    ctx.shadowBlur = 0;
    ctx.strokeStyle = '#ffffff';
    ctx.lineWidth = 2;
    ctx.stroke();

    ctx.fillStyle = '#ffffff';
    ctx.font = '12px sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(player.nickname || 'Player', x, y - 16);

    ctx.restore();
}
/**
 * Σχεδίαση με ρεαλιστική μάσκα φακού (όλα σκοτεινά εκτός από τη δέσμη)
 */
function renderGame() {
    if (!ctx || !window.PlayerColors) return;

    const { width, height } = roomConfig;
    const centerX = playerState.x + playerState.size / 2;
    const centerY = playerState.y + playerState.size / 2;
    const angle = hasPointerMoved ? aimAngle : getDirectionAngle(playerState.direction);

    ctx.clearRect(0, 0, width, height);

    // ΣΤΡΩΣΗ 1: Σχεδίαση ολόκληρου του δωματίου στο σκοτάδι
    drawRoomElements(false);

    // ΣΤΡΩΣΗ 2: Αποκάλυψη του δωματίου ΜΟΝΟ μέσα στον κώνο του φακού μπροστά από τον παίκτη
    const tipOffset = 10;
    const srcX = centerX + Math.cos(angle) * tipOffset;
    const srcY = centerY + Math.sin(angle) * tipOffset;

    const smoothBeamLength = 250;
    const narrowSpread = Math.PI / 5;

    ctx.save();
    ctx.beginPath();
    ctx.moveTo(srcX, srcY);
    ctx.arc(srcX, srcY, smoothBeamLength, angle - narrowSpread, angle + narrowSpread);
    ctx.closePath();
    ctx.clip();

    // Ζωγραφίζουμε τα φωτισμένα εκθέματα, τα ονόματά τους και το δάπεδο μέσα στον φακό
    drawRoomElements(true);

    // Απαλή λάμψη φακού που σβήνει ομαλά στην άκρη
    const coneGrad = ctx.createRadialGradient(srcX, srcY, 5, srcX, srcY, smoothBeamLength);
    coneGrad.addColorStop(0, 'rgba(255, 255, 200, 0.22)');
    coneGrad.addColorStop(0.65, 'rgba(255, 255, 180, 0.06)');
    coneGrad.addColorStop(1, 'rgba(0, 0, 0, 0.85)');
    ctx.fillStyle = coneGrad;
    ctx.fillRect(0, 0, width, height);
    ctx.restore();

    // ΣΤΡΩΣΗ 3: Ένδειξη [I] Πληροφορίες πάνω από κοντινό έκθεμα
    const nearby = typeof getNearbyExhibit === 'function' ? getNearbyExhibit() : null;
    if (nearby && roomConfig.alarmTriggered) {
        ctx.fillStyle = '#00d2ff';
        ctx.font = 'bold 12px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('[I] Πληροφορίες', nearby.x + nearby.width / 2, nearby.y - 8);
    }

    // Ένδειξη [Q] κοντά στην πόρτα της Sully (για άνοιγμα QR)
    const nearbyDoor = getNearbySullyDoor();
    if (nearbyDoor && roomConfig.alarmTriggered) {
        const dcx = nearbyDoor.x + (nearbyDoor.width || 0) / 2;
        const dcy = nearbyDoor.y - 12;
        ctx.save();
        ctx.fillStyle = '#e6c36a';
        ctx.font = 'bold 12px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText('[Q] QR Πόρτας', dcx, dcy);
        ctx.restore();
    }

    // ΣΤΡΩΣΗ 4: Πραγματικοί συμπαίκτες και τοπικός παίκτης
    for (const player of networkPlayers.values()) {
        drawNetworkPlayer(player);
    }

    drawNetworkPlayer(playerState);
}

let isIntroAutoWalking = true;

// Αρχικοποίηση χειρισμού, intro & πρώτου render
initPlayerControls((state, moved) => {
    if (isPanicSequenceRunning || isIntroAutoWalking) return;

    if (moved) {
        if (typeof gameSocket !== 'undefined') {
            gameSocket.sendMove(state);
        }
    }

    renderGame();
});

renderGame();

document.addEventListener('DOMContentLoaded', () => {
    renderGame();
}, { once: true });