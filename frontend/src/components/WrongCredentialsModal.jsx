import './Modal.css'

const WrongCredentialsModal = ({ onClose }) => {
  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-content suspended-modal" onClick={(e) => e.stopPropagation()}>
        <div className="suspended-icon-container">
          <div className="suspended-icon">⚠️</div>
        </div>
        <h2>Invalid Credentials</h2>
        <p className="suspended-message">
          The F-Number or password you entered is incorrect. Please check your credentials and try again.
        </p>
        <div className="modal-actions">
          <button type="button" onClick={onClose} className="primary-button">
            OK
          </button>
        </div>
      </div>
    </div>
  )
}

export default WrongCredentialsModal

