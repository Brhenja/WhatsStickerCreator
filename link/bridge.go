// Package wabridge es el cliente NO OFICIAL de WhatsApp (whatsmeow) usado para
// vincular la app como dispositivo y enviar stickers con audio al propio número.
package wabridge

import (
	"context"
	"errors"
	"os"
	"sync"
	"time"

	_ "github.com/mattn/go-sqlite3"
	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/store/sqlstore"
	"go.mau.fi/whatsmeow/types/events"
	waLog "go.mau.fi/whatsmeow/util/log"
	"google.golang.org/protobuf/proto"
)

type session struct {
	client    *whatsmeow.Client
	container *sqlstore.Container
	cancel    context.CancelFunc
	result    chan error
}

func (s *session) close() {
	s.client.Disconnect()
	s.cancel()
	_ = s.container.Close()
}

var (
	mu      sync.Mutex
	pending *session
)

func open(dbPath string, timeout time.Duration) (*session, context.Context, error) {
	ctx, cancel := context.WithTimeout(context.Background(), timeout)
	container, err := sqlstore.New(ctx, "sqlite3", "file:"+dbPath+"?_foreign_keys=on", waLog.Noop)
	if err != nil {
		cancel()
		return nil, nil, err
	}
	device, err := container.GetFirstDevice(ctx)
	if err != nil {
		cancel()
		_ = container.Close()
		return nil, nil, err
	}
	return &session{
		client:    whatsmeow.NewClient(device, waLog.Noop),
		container: container,
		cancel:    cancel,
		result:    make(chan error, 1),
	}, ctx, nil
}

// IsLinked indica si hay una sesión vinculada guardada.
func IsLinked(dbPath string) bool {
	if _, err := os.Stat(dbPath); err != nil {
		return false
	}
	s, _, err := open(dbPath, 10*time.Second)
	if err != nil {
		return false
	}
	defer s.close()
	return s.client.Store.ID != nil
}

// StartLink devuelve el código que se escribe en WhatsApp > Dispositivos vinculados.
// phone: solo dígitos, con código de país. Después hay que llamar a WaitLink.
func StartLink(dbPath string, phone string) (string, error) {
	mu.Lock()
	defer mu.Unlock()
	if pending != nil {
		pending.close()
		pending = nil
	}
	s, ctx, err := open(dbPath, 4*time.Minute)
	if err != nil {
		return "", err
	}
	ok := false
	defer func() {
		if !ok {
			s.close()
		}
	}()
	if s.client.Store.ID != nil {
		return "", errors.New("la cuenta ya está vinculada")
	}
	report := func(err error) {
		select {
		case s.result <- err:
		default:
		}
	}
	s.client.AddEventHandler(func(raw any) {
		switch event := raw.(type) {
		case *events.Connected:
			report(nil) // llega después de emparejar y reconectar
		case *events.PairError:
			report(event.Error)
		}
	})
	qr, err := s.client.GetQRChannel(ctx)
	if err != nil {
		return "", err
	}
	if err = s.client.Connect(); err != nil {
		return "", err
	}
	select {
	case <-qr: // conexión lista para pedir el código
	case <-time.After(30 * time.Second):
		return "", errors.New("sin respuesta de WhatsApp")
	}
	code, err := s.client.PairPhone(ctx, phone, true, whatsmeow.PairClientChrome, "Chrome (Linux)")
	if err != nil {
		return "", err
	}
	go func() {
		for item := range qr {
			if item.Event == "timeout" {
				report(errors.New("el código venció"))
			}
		}
	}()
	pending = s
	ok = true
	return code, nil
}

// WaitLink bloquea hasta que el teléfono confirme el código.
func WaitLink(seconds int) error {
	mu.Lock()
	s := pending
	mu.Unlock()
	if s == nil {
		return errors.New("no hay una vinculación en curso")
	}
	var err error
	select {
	case err = <-s.result:
		if err == nil {
			time.Sleep(8 * time.Second) // sincronización inicial
		}
	case <-time.After(time.Duration(seconds) * time.Second):
		err = errors.New("tiempo de espera agotado")
	}
	mu.Lock()
	defer mu.Unlock()
	if pending == s {
		s.close()
		pending = nil
	}
	return err
}

func connect(dbPath string) (*session, context.Context, error) {
	s, ctx, err := open(dbPath, 2*time.Minute)
	if err != nil {
		return nil, nil, err
	}
	if s.client.Store.ID == nil {
		s.close()
		return nil, nil, errors.New("la cuenta no está vinculada")
	}
	if err = s.client.Connect(); err != nil {
		s.close()
		return nil, nil, err
	}
	if !s.client.WaitForConnection(40 * time.Second) {
		s.close()
		return nil, nil, errors.New("no se pudo conectar; probá vincular de nuevo")
	}
	return s, ctx, nil
}

// SendSoundSticker sube ambos archivos, envía el sticker al propio número y se desconecta.
func SendSoundSticker(dbPath string, webpPath string, oggPath string, seconds int, waveform []byte) error {
	mu.Lock()
	defer mu.Unlock()
	sticker, err := os.ReadFile(webpPath)
	if err != nil {
		return err
	}
	audio, err := os.ReadFile(oggPath)
	if err != nil {
		return err
	}
	s, ctx, err := connect(dbPath)
	if err != nil {
		return err
	}
	defer s.close()

	audioUp, err := s.client.Upload(ctx, audio, whatsmeow.MediaAudio)
	if err != nil {
		return err
	}
	stickerUp, err := s.client.Upload(ctx, sticker, whatsmeow.MediaImage)
	if err != nil {
		return err
	}
	now := time.Now().Unix()
	audioMessage := &waE2E.AudioMessage{
		URL:               proto.String(audioUp.URL),
		DirectPath:        proto.String(audioUp.DirectPath),
		MediaKey:          audioUp.MediaKey,
		MediaKeyTimestamp: proto.Int64(now),
		FileSHA256:        audioUp.FileSHA256,
		FileEncSHA256:     audioUp.FileEncSHA256,
		FileLength:        proto.Uint64(audioUp.FileLength),
		Mimetype:          proto.String("audio/ogg; codecs=opus"),
		Seconds:           proto.Uint32(uint32(seconds)),
		PTT:               proto.Bool(true),
		Waveform:          waveform,
	}
	message := &waE2E.StickerMessage{
		URL:               proto.String(stickerUp.URL),
		DirectPath:        proto.String(stickerUp.DirectPath),
		MediaKey:          stickerUp.MediaKey,
		MediaKeyTimestamp: proto.Int64(now),
		FileSHA256:        stickerUp.FileSHA256,
		FileEncSHA256:     stickerUp.FileEncSHA256,
		FileLength:        proto.Uint64(stickerUp.FileLength),
		Mimetype:          proto.String("image/webp"),
		Width:             proto.Uint32(512),
		Height:            proto.Uint32(512),
		IsAnimated:        proto.Bool(true),
		Audio:             &waE2E.StickerMessage_AudioMessage{AudioMessage: audioMessage},
	}
	_, err = s.client.SendMessage(ctx, s.client.Store.ID.ToNonAD(), &waE2E.Message{StickerMessage: message})
	if err != nil {
		return err
	}
	time.Sleep(3 * time.Second) // permite completar acuses antes de desconectar
	return nil
}

// Logout desvincula el dispositivo en el servidor.
func Logout(dbPath string) error {
	mu.Lock()
	defer mu.Unlock()
	s, ctx, err := connect(dbPath)
	if err != nil {
		return err
	}
	defer s.close()
	return s.client.Logout(ctx)
}
