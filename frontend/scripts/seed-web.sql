-- Disposable web CI only. Write a real outbox row alongside its Catalog book.
BEGIN;
INSERT INTO books(id,title,author,description,release_year,cover_url,isbn,page_count,publisher,version,created_at)
VALUES ('01930f09-61c0-7000-a00f-0cce4211cc41','O mapa do vento','A. Silva','Uma viagem',2026,
        'https://example.invalid/cover.jpg','9780132350884',300,'Fixture',0,now());
INSERT INTO book_genre_id (book_id, genre_id)
SELECT '01930f09-61c0-7000-a00f-0cce4211cc41', id FROM genres WHERE name='Fantasia';
WITH fixture AS (SELECT gen_random_uuid() AS event_id, * FROM books WHERE id='01930f09-61c0-7000-a00f-0cce4211cc41')
INSERT INTO outbox_events(event_id,aggregate_type,aggregate_id,aggregate_version,event_type,topic,message_key,payload)
SELECT event_id,'BOOK',id,0,'BookChangedEvent','book-events',id::text,
       jsonb_build_object('eventId',event_id,'occurredAt',now(),'bookId',id,'revision',0,'kind','CREATED',
        'state',jsonb_build_object('title',title,'description',description,'releaseYear',release_year,
          'coverUrl',cover_url,'author',author,'isbn',isbn,'pageCount',page_count,'publisher',publisher,
          'genres',jsonb_build_array('Fantasy')))
FROM fixture;
COMMIT;
